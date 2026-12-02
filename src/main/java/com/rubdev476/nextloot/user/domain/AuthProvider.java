package com.rubdev476.nextloot.user.domain;

/**
 * Supported external OAuth 2.0 identity providers.
 * Designed for extensibility: Google is enabled first and Facebook can be integrated
 * via a new extractor Strategy without altering the domain model or database schema.
 */
public enum AuthProvider {

    /** Google OAuth 2.0 / OpenID Connect identity provider. */
    GOOGLE,

    /** Facebook OAuth 2.0 identity provider (planned extension). */
    FACEBOOK
}
