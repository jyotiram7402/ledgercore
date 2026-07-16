package com.ledgercore.gateway.config;

import com.ledgercore.common.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The gateway does not <em>enforce</em> authentication (each service validates
 * the JWT itself). It only parses the token to derive a per-user rate-limit key,
 * so it needs the same {@link JwtService}.
 */
@Configuration
public class JwtConfig {

    @Bean
    public JwtService jwtService(
            @Value("${ledgercore.jwt.secret}") String secret,
            @Value("${ledgercore.jwt.issuer:ledgercore}") String issuer,
            @Value("${ledgercore.jwt.expiry-seconds:3600}") long expirySeconds) {
        return new JwtService(secret, issuer, expirySeconds);
    }
}
