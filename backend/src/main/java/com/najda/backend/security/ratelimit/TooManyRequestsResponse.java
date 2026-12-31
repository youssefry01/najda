package com.najda.backend.security.ratelimit;

import com.najda.backend.exceptions.TooManyRequestsException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;

/** The refusal of a filter, in the same shape as every other API error. */
final class TooManyRequestsResponse {

    private TooManyRequestsResponse() {}

    static void write(HttpServletResponse response, TooManyRequestsException refusal) throws IOException {
        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, refusal.getRetryAfter().plusMillis(999).toSeconds())));
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":429,\"message\":\"Too many requests.\",\"errors\":[\"Too many requests. Please try again later.\"]}");
    }
}
