package com.ledgercore.common.security;

import java.util.List;

/**
 * The identity extracted from a validated JWT: the user id (token subject) and
 * granted roles (e.g. {@code USER}, {@code ADMIN}).
 */
public record AuthenticatedUser(String userId, List<String> roles) {

    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }
}
