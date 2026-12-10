package com.najda.backend.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Regression: the ai service (uvicorn) loses the body of a POST that asks to upgrade to HTTP/2 ("Upgrade: h2c")
 * and the backend got "400 Invalid HTTP request received" for every triage. The clients must speak plain HTTP/1.1.
 */
class AiHttpVersionTest {

    @Test
    void postsToTheAiServiceAsPlainHttp11() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<String> head = CompletableFuture.supplyAsync(() -> {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    for (String line; (line = in.readLine()) != null && !line.isEmpty(); ) sb.append(line).append('\n');
                    OutputStream out = s.getOutputStream();
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}"
                            .getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    return sb.toString();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });

            RestClient client = RestClient.builder()
                    .baseUrl("http://localhost:" + server.getLocalPort())
                    .requestFactory(new JdkClientHttpRequestFactory(AiConfig.http11()))
                    .build();
            client.post().uri("/v1/emergency/analyze").body(Map.of("report", "x")).retrieve().toBodilessEntity();

            String request = head.get(10, TimeUnit.SECONDS).toLowerCase();
            assertTrue(request.startsWith("post /v1/emergency/analyze http/1.1"), request);
            assertFalse(request.contains("upgrade"), request);
            assertFalse(request.contains("http2-settings"), request);
        }
    }
}
