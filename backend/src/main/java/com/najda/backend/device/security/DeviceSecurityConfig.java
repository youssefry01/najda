package com.najda.backend.device.security;

import com.najda.backend.device.config.DeviceProperties;
import com.najda.backend.device.repository.DeviceRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * A separate security chain for /api/devices/**: devices authenticate with a signed request, never with a Firebase
 * token, and nothing else in the application is reachable through it. It is matched first (Order 1); every other URL
 * still goes through the existing chain in SecurityConfig, unchanged.
 */
@Configuration
public class DeviceSecurityConfig {

    @Bean
    public DeviceRequestAuthenticator deviceRequestAuthenticator(DeviceProperties properties, DeviceRepository devices,
                                                                 DeviceKeyService keys, NonceRegistry nonces,
                                                                 Clock clock) {
        DeviceDirectory directory = publicId -> devices.findByPublicId(publicId)
                .map(device -> new DeviceCredentials(device.getId(), device.getPublicId(), device.getStatus(),
                        device.getKeyVersion(), device.getPreviousKeyValidUntil()));
        return new DeviceRequestAuthenticator(properties, directory, keys, nonces, clock);
    }

    @Bean
    @Order(1)
    public SecurityFilterChain deviceSecurityFilterChain(HttpSecurity http, DeviceRequestAuthenticator authenticator,
                                                         DeviceProperties properties, Clock clock) throws Exception {
        DeviceAuthenticationFilter filter = new DeviceAuthenticationFilter(authenticator, properties, clock);

        http
            .securityMatcher("/api/devices/**")
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, ex) -> DeviceErrorWriter.write(
                        response, 401, "BAD_SIGNATURE", "Request signature rejected.",
                        clock.instant().getEpochSecond(), null))
                .accessDeniedHandler((request, response, ex) -> DeviceErrorWriter.write(
                        response, 403, "FORBIDDEN", "Not allowed.", clock.instant().getEpochSecond(), null)))
            .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}