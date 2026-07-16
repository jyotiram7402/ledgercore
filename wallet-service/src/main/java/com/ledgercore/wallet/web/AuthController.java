package com.ledgercore.wallet.web;

import com.ledgercore.common.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <b>Demonstration</b> token issuer so the API can be exercised without an
 * external identity provider. It mints a signed JWT for the requested subject
 * and roles. In production this endpoint would be replaced by a real IdP
 * (Keycloak/Auth0/Cognito); token <em>verification</em> everywhere else is
 * unchanged.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final JwtService jwtService;

    public AuthController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @PostMapping("/token")
    public TokenResponse issueToken(@Valid @RequestBody TokenRequest request) {
        String token = jwtService.issue(request.username(), request.rolesOrDefault());
        return new TokenResponse(token, "Bearer", jwtService.expirySeconds());
    }
}
