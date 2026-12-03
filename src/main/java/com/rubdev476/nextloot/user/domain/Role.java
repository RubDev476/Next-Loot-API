package com.rubdev476.nextloot.user.domain;

/**
 * Authorization roles supported by the NextLoot marketplace.
 * Simplified to two roles so every authenticated member ({@link #ROLE_USER}) can both
 * browse and publish hardware listings without friction, while {@link #ROLE_ADMIN}
 * protects internal observability and future moderation operations.
 */
public enum Role {

    /** Standard marketplace member role assigned automatically to every registered user. */
    ROLE_USER,

    /** Internal platform operator role (never assignable through public REST endpoints). */
    ROLE_ADMIN
}
