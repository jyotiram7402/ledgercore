package com.ledgercore.wallet.security;

import com.ledgercore.common.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the shared {@link JwtService} from configuration/environment. */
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
