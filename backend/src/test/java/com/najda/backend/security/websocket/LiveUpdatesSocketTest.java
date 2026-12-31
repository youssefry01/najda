package com.najda.backend.security.websocket;

import static com.najda.backend.support.TestUsers.disabled;
import static com.najda.backend.support.TestUsers.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.najda.backend.config.WebSocketConfig;
import com.najda.backend.security.configuration.CorsProperties;
import com.najda.backend.security.token.InvalidTokenException;
import com.najda.backend.security.token.TokenVerifier;
import com.najda.backend.security.token.VerifiedToken;
import com.najda.backend.user.repository.UserRepository;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.websocket.server.WsSci;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Opens real sockets against the real WebSocket configuration: what an unknown or a disabled person gets is nothing. */
class LiveUpdatesSocketTest {

    private static Tomcat tomcat;
    private static AnnotationConfigWebApplicationContext context;
    private static String url;

    @Configuration
    @Import({WebSocketConfig.class, StompAccessInterceptor.class, LiveTopicPolicy.class})
    static class SocketOnly {

        @Bean
        CorsProperties corsProperties() {
            return new CorsProperties(List.of("http://localhost:3000"), Duration.ofHours(1));
        }

        @Bean
        TokenVerifier tokenVerifier() throws InvalidTokenException {
            TokenVerifier verifier = mock(TokenVerifier.class);
            when(verifier.verify(anyString())).thenAnswer(call -> {
                String token = call.getArgument(0);
                if (token.equals("expired")) throw new InvalidTokenException("expired", null);
                return new VerifiedToken(token, null, false, null);
            });
            return verifier;
        }

        @Bean
        UserRepository userRepository() {
            UserRepository users = mock(UserRepository.class);
            when(users.findByFirebaseUidWithAssociations(any())).thenReturn(Optional.empty());
            when(users.findByFirebaseUidWithAssociations("citizen")).thenReturn(Optional.of(user(1, "CITIZEN")));
            when(users.findByFirebaseUidWithAssociations("disabled")).thenReturn(Optional.of(disabled(2, "DISPATCHER")));
            return users;
        }
    }

    @BeforeAll
    static void start() throws Exception {
        context = new AnnotationConfigWebApplicationContext();
        context.register(SocketOnly.class);
        tomcat = new Tomcat();
        tomcat.setBaseDir(System.getProperty("java.io.tmpdir"));
        tomcat.setPort(0);
        Context app = tomcat.addContext("", null);
        app.addServletContainerInitializer(new WsSci(), null);
        Tomcat.addServlet(app, "dispatcher", new DispatcherServlet(context)).setLoadOnStartup(1);
        app.addServletMappingDecoded("/", "dispatcher");
        tomcat.getConnector();
        tomcat.start();
        url = "ws://localhost:" + tomcat.getConnector().getLocalPort() + "/ws";
    }

    @AfterAll
    static void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    @Test
    void aSignedInUserHearsThatIncidentsChanged() throws Exception {
        StompSession session = connect("citizen").get(5, TimeUnit.SECONDS);
        BlockingQueue<String> heard = listen(session, "/topic/incidents");

        context.getBean(SimpMessagingTemplate.class).convertAndSend("/topic/incidents", (Object) Map.of("type", "refresh"));

        assertEquals("{\"type\":\"refresh\"}", heard.poll(5, TimeUnit.SECONDS));
        session.disconnect();
    }

    @Test
    void nobodyConnectsWithoutAValidSignInOfAnEnabledAccount() {
        for (String token : new String[] {null, "expired", "unknown-person", "disabled"}) {
            CompletableFuture<StompSession> attempt = connect(token);
            assertThrows(ExecutionException.class, () -> attempt.get(5, TimeUnit.SECONDS), "token: " + token);
        }
    }

    @Test
    void listeningToSomeoneElsesNotificationsEndsTheConnection() throws Exception {
        StompSession session = connect("citizen").get(5, TimeUnit.SECONDS);
        listen(session, "/topic/users/99/notifications");
        assertTrue(closes(session));
    }

    @Test
    void aClientCanNeverPublishAForgedMessageToOtherClients() throws Exception {
        StompSession victim = connect("citizen").get(5, TimeUnit.SECONDS);
        BlockingQueue<String> heard = listen(victim, "/topic/incidents/7/chat");

        StompSession attacker = connect("citizen").get(5, TimeUnit.SECONDS);
        attacker.send("/topic/incidents/7/chat", "{\"content\":\"forged\"}".getBytes(StandardCharsets.UTF_8));

        assertTrue(closes(attacker));
        assertNull(heard.poll(500, TimeUnit.MILLISECONDS));

        // The victim is still listening: a genuine nudge does arrive.
        context.getBean(SimpMessagingTemplate.class)
                .convertAndSend("/topic/incidents/7/chat", (Object) Map.of("type", "refresh"));
        assertEquals("{\"type\":\"refresh\"}", heard.poll(5, TimeUnit.SECONDS));
        victim.disconnect();
    }

    private static CompletableFuture<StompSession> connect(String token) {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        StompHeaders headers = new StompHeaders();
        if (token != null) headers.add("Authorization", "Bearer " + token);
        return client.connectAsync(url, new WebSocketHttpHeaders(), headers, new StompSessionHandlerAdapter() {});
    }

    private static BlockingQueue<String> listen(StompSession session, String topic) throws InterruptedException {
        BlockingQueue<String> heard = new LinkedBlockingQueue<>();
        assertNotNull(session.subscribe(topic, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                heard.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        }));
        Thread.sleep(300);   // the broker has no receipt support: give the subscription time to register
        return heard;
    }

    private static boolean closes(StompSession session) throws InterruptedException {
        for (int i = 0; i < 50 && session.isConnected(); i++) Thread.sleep(100);
        return !session.isConnected();
    }
}
