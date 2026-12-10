package com.najda.backend.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestClient;

/** HTTP client + thread pool for the AI model service (the Python service in /ai). @EnableAsync lives in NotificationConfig. */
@Configuration
public class AiConfig {

    /**
     * HTTP/1.1 on purpose. Java's client defaults to HTTP/2 and, on plain http://, asks the server to upgrade
     * ("Upgrade: h2c"). The Python service (uvicorn) does not speak h2c and answers a POST that carries that
     * upgrade with "400 Invalid HTTP request received", so every triage call failed before it reached the model.
     */
    static HttpClient http11() {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Bean("aiRestClient")
    RestClient aiRestClient(@Value("${najda.ai.url}") String url,
                            @Value("${najda.ai.api-key}") String apiKey,
                            @Value("${najda.ai.timeout-seconds:60}") int timeoutSeconds) {
        var factory = new JdkClientHttpRequestFactory(http11());
        // One report = two sequential LLM calls (seconds, not milliseconds). Callers run this off the request thread.
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return RestClient.builder()
                .baseUrl(url)
                .requestFactory(factory)
                .defaultHeader("X-Api-Key", apiKey)
                .build();
    }

    /**
     * Emergency triage runs the AI team's model on the server's CPU: ~1.5-2 minutes per report, and a report can
     * wait for another one (prod and test share the model) before its turn. It gets its own client so this long
     * timeout never applies to the other AI calls.
     */
    @Bean("aiTriageRestClient")
    RestClient aiTriageRestClient(@Value("${najda.ai.url}") String url,
                                  @Value("${najda.ai.api-key}") String apiKey,
                                  @Value("${najda.ai.triage-timeout-seconds:900}") int timeoutSeconds) {
        var factory = new JdkClientHttpRequestFactory(http11());
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return RestClient.builder()
                .baseUrl(url)
                .requestFactory(factory)
                .defaultHeader("X-Api-Key", apiKey)
                .build();
    }

    /**
     * One thread on purpose: the model analyses one report at a time, so more threads would only queue inside the
     * AI service instead of here (where duplicates are merged and stale work is skipped).
     */
    @Bean("triageExecutor")
    Executor triageExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("triage-");
        executor.initialize();
        return executor;
    }

    /** Media model calls run for many seconds; they get their own pool so they never starve priority scoring. */
    @Bean("transcriptionExecutor")
    Executor transcriptionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("stt-");
        executor.initialize();
        return executor;
    }

    @Bean("aiExecutor")
    Executor aiExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ai-");
        executor.initialize();
        return executor;
    }
}
