package com.najda.backend.device.security;

import com.najda.backend.device.config.DeviceProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Servlet adapter for {@link DeviceRequestAuthenticator}: reads the raw body once, asks the authenticator, then either
 * answers with the device error format or lets the request through with the device as its principal.
 *
 * Deliberately NOT a Spring bean: a bean would be registered for every request of the application. It is created by
 * {@link DeviceSecurityConfig} and runs only inside the /api/devices/** filter chain.
 */
public class DeviceAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DeviceAuthenticationFilter.class);

    private final DeviceRequestAuthenticator authenticator;
    private final DeviceProperties properties;
    private final Clock clock;

    public DeviceAuthenticationFilter(DeviceRequestAuthenticator authenticator, DeviceProperties properties, Clock clock) {
        this.authenticator = authenticator;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        // One byte more than allowed: enough to notice an oversized body without ever reading all of it.
        byte[] body = request.getInputStream().readNBytes(properties.maxBodyBytes() + 1);

        SignedRequest signed = new SignedRequest(
                request.getMethod(),
                request.getRequestURI(),
                request.getHeader("X-Device-Id"),
                request.getHeader("X-Key-Version"),
                request.getHeader("X-Timestamp"),
                request.getHeader("X-Nonce"),
                request.getHeader("X-Signature"),
                body);

        switch (authenticator.authenticate(signed)) {
            case AuthOutcome.Rejected rejected -> {
                log.warn("Device request refused: device={} status={} reason={}",
                        rejected.deviceId(), rejected.status(), rejected.reason());
                DeviceErrorWriter.write(response, rejected.status(), rejected.code(), rejected.message(),
                        clock.instant().getEpochSecond(), properties.verboseAuthErrors() ? rejected.reason() : null);
            }
            case AuthOutcome.Accepted accepted -> {
                AuthenticatedDevice principal = new AuthenticatedDevice(
                        accepted.device().id(), accepted.device().publicId());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority("ROLE_DEVICE"))));
                chain.doFilter(new CachedBodyRequest(request, body), response);
            }
        }
    }
}