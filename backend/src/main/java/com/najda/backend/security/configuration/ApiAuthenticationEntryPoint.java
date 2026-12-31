package com.najda.backend.security.configuration;

import com.najda.backend.security.filter.FirebaseTokenAuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/** Answers a request that needs a signed-in user but has none, in the same JSON shape as every other API error. */
@Component
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException cause)
            throws IOException {
        boolean disabled = request.getAttribute(FirebaseTokenAuthFilter.ACCOUNT_DISABLED) != null;
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.getWriter().write(disabled
                ? "{\"status\":403,\"message\":\"This account has been disabled.\",\"errors\":[\"ACCOUNT_DISABLED\"]}"
                : "{\"status\":403,\"message\":\"Please sign in to continue.\",\"errors\":[\"NOT_AUTHENTICATED\"]}");
    }
}
