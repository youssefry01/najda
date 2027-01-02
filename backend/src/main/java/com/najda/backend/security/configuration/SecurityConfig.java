package com.najda.backend.security.configuration;

import java.util.List;
import com.najda.backend.security.filter.FirebaseTokenAuthFilter;
import com.najda.backend.security.ratelimit.FloodFilter;
import com.najda.backend.security.ratelimit.UserChangeLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.http.HttpMethod;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final FirebaseTokenAuthFilter firebaseTokenAuthFilter;
    private final CorsProperties corsProperties;
    private final ApiAuthenticationEntryPoint authenticationEntryPoint;
    private final FloodFilter floodFilter;
    private final UserChangeLimitFilter userChangeLimitFilter;

    public SecurityConfig(FirebaseTokenAuthFilter firebaseTokenAuthFilter, CorsProperties corsProperties,
                          ApiAuthenticationEntryPoint authenticationEntryPoint, FloodFilter floodFilter,
                          UserChangeLimitFilter userChangeLimitFilter) {
        this.firebaseTokenAuthFilter = firebaseTokenAuthFilter;
        this.corsProperties = corsProperties;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.floodFilter = floodFilter;
        this.userChangeLimitFilter = userChangeLimitFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> {})
            // Every request carries its own token: no server-side session is needed or created.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(errors -> errors.authenticationEntryPoint(authenticationEntryPoint))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/api/auth/register/citizen").permitAll()
                .requestMatchers(HttpMethod.POST,
                        "/api/auth/register/otp/send",
                        "/api/auth/register/otp/verify",
                        "/api/auth/register/citizen/password",
                        "/api/kyc/webhook").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/email-exists").permitAll()
                .requestMatchers("/api/health").permitAll()
                .requestMatchers("/api/status").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/legal/documents/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/app/version").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/first-aid").permitAll()
                // A browser cannot send a Bearer token with the handshake: the token is checked in the STOMP CONNECT
                // frame instead, before anything can be subscribed to (see StompAccessInterceptor).
                .requestMatchers("/ws/**").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(firebaseTokenAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(floodFilter, FirebaseTokenAuthFilter.class)
            .addFilterAfter(userChangeLimitFilter, FirebaseTokenAuthFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Authorization"));
        // Authentication is a Bearer token in a header, never a cookie, so credentials are not needed.
        config.setAllowCredentials(false);
        config.setMaxAge(corsProperties.maxAge());

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}