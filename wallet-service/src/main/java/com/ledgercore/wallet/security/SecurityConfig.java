package com.ledgercore.wallet.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgercore.common.error.ApiError;
import com.ledgercore.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.HttpMethod;

import java.io.IOException;
import java.util.UUID;

/**
 * Stateless JWT security.
 *
 * <p>Public: the demo token issuer, health/info/prometheus, and Swagger.
 * Admin-only: reversals and reconciliation. Everything else requires a valid
 * token. Object-level (IDOR) checks are enforced in the controllers using the
 * authenticated user id.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtAuthenticationFilter jwtAuthenticationFilter)
            throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Static demo UI (served from src/main/resources/static).
                        .requestMatchers("/", "/index.html", "/favicon.ico").permitAll()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/health",
                                "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html",
                                "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/transfers/*/reverse").hasRole("ADMIN")
                        .requestMatchers("/api/v1/ledger/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) -> writeError(response, request,
                HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                "Authentication required or token invalid");
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) -> writeError(response, request,
                HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN,
                "You do not have permission to access this resource");
    }

    private void writeError(HttpServletResponse response, HttpServletRequest request,
                            HttpStatus status, ErrorCode code, String message) throws IOException {
        String header = request.getHeader("X-Trace-Id");
        String traceId = (header != null && !header.isBlank()) ? header : UUID.randomUUID().toString();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError body = ApiError.of(code, message, traceId, request.getRequestURI());
        objectMapper.writeValue(response.getWriter(), body);
    }
}
