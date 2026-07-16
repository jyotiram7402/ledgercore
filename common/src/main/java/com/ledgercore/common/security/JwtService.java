package com.ledgercore.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Issues and verifies HS256 JWTs with a shared secret. Shared by the services
 * (which validate) and the gateway (which reads the subject for rate limiting).
 *
 * <p>The secret must be at least 32 bytes (256 bits) for HS256. In production the
 * demo issuer would be replaced by a real identity provider; verification here
 * stays the same.
 */
public class JwtService {

    public static final String ROLES_CLAIM = "roles";

    private final SecretKey key;
    private final String issuer;
    private final long expirySeconds;

    public JwtService(String secret, String issuer, long expirySeconds) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must be at least 32 bytes (256 bits) for HS256");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.expirySeconds = expirySeconds;
    }

    /** Mint a signed token for the given subject and roles. */
    public String issue(String subject, List<String> roles) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(subject)
                .claim(ROLES_CLAIM, roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirySeconds)))
                .signWith(key)
                .compact();
    }

    /**
     * Verify signature, issuer and expiry, and extract the identity.
     *
     * @throws io.jsonwebtoken.JwtException if the token is invalid or expired
     */
    @SuppressWarnings("unchecked")
    public AuthenticatedUser parse(String token) {
        Jws<Claims> jws = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token);
        Claims claims = jws.getPayload();
        Object rawRoles = claims.get(ROLES_CLAIM);
        List<String> roles = (rawRoles instanceof List<?> list)
                ? list.stream().map(String::valueOf).toList()
                : List.of();
        return new AuthenticatedUser(claims.getSubject(), roles);
    }

    public long expirySeconds() {
        return expirySeconds;
    }
}
