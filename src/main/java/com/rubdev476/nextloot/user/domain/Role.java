package com.rubdev476.nextloot.user.domain;

/**
 * Authorization roles supported by the NextLoot marketplace.
 * Enum names align with the PostgreSQL check constraint and frontend marketplace contracts.
 */
public enum Role {

    /** Standard buyer role granted by default to every newly registered OAuth user. */
    ROLE_CLIENTE(true),

    /** Seller role required to publish, edit, and soft-delete hardware listings. */
    ROLE_PROVEEDOR(true),

    /** Internal platform operator role (never self-assignable through public profile endpoints). */
    ROLE_ADMIN(false);

    private final boolean selfAssignable;

    Role(boolean selfAssignable) {
        this.selfAssignable = selfAssignable;
    }

    /**
     * Indicates whether a regular user may grant or revoke this role on their own profile
     * during onboarding or profile editing (OWASP API3 privilege-escalation guard).
     *
     * @return {@code true} for {@link #ROLE_CLIENTE} and {@link #ROLE_PROVEEDOR}; {@code false} for {@link #ROLE_ADMIN}.
     */
    public boolean isSelfAssignable() {
        return selfAssignable;
    }
}
