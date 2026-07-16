package com.ledgercore.wallet.security;

import com.ledgercore.wallet.service.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Helpers for reading the authenticated principal and enforcing object-level access. */
public final class SecurityUtils {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";

    private SecurityUtils() {
    }

    /** The authenticated user id (JWT subject). */
    public static String currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ForbiddenException("No authenticated user");
        }
        return auth.getName();
    }

    public static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(ROLE_ADMIN::equals);
    }

    /**
     * Enforce that the current user owns {@code ownerId}, unless they are an admin.
     * Prevents IDOR: a user may only act on their own wallets.
     */
    public static void requireOwnershipOrAdmin(String ownerId) {
        if (isAdmin()) {
            return;
        }
        if (!currentUserId().equals(ownerId)) {
            throw new ForbiddenException("You may only access your own wallets");
        }
    }
}
