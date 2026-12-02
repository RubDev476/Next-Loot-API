-- =============================================================================
-- V1__create_schema.sql
-- Initial relational schema for NextLoot API on PostgreSQL 16.
-- Tables: users, user_roles, products, refresh_tokens, idempotency_keys,
--         security_audit_logs.
-- Public entities use UUID primary keys to prevent sequential ID enumeration
-- (OWASP API1 - BOLA/IDOR hardening).
-- =============================================================================

-- 1. Users table (OAuth 2.0 identity + seller/buyer profile metadata)
CREATE TABLE users (
    id                UUID         PRIMARY KEY,
    oauth_provider    VARCHAR(30)  NOT NULL,
    oauth_provider_id VARCHAR(120) NOT NULL,
    name              VARCHAR(100) NOT NULL,
    email             VARCHAR(160) NOT NULL UNIQUE,
    phone             VARCHAR(20),
    avatar_url        VARCHAR(500),
    avatar_customized BOOLEAN      NOT NULL DEFAULT FALSE,
    user_type         VARCHAR(20)  NOT NULL DEFAULT 'PARTICULAR',
    verified          BOOLEAN      NOT NULL DEFAULT FALSE,
    profile_completed BOOLEAN      NOT NULL DEFAULT FALSE,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_users_oauth_provider UNIQUE (oauth_provider, oauth_provider_id),
    CONSTRAINT chk_users_user_type CHECK (user_type IN ('PARTICULAR', 'EMPRESA'))
);

-- 2. User roles join table (N:M roles per user)
CREATE TABLE user_roles (
    user_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    VARCHAR(30) NOT NULL,
    PRIMARY KEY (user_id, role),
    CONSTRAINT chk_user_roles_role CHECK (role IN ('ROLE_CLIENTE', 'ROLE_PROVEEDOR', 'ROLE_ADMIN'))
);

-- 3. Products table (optimistic locking via version + soft delete via deleted_at)
CREATE TABLE products (
    id           UUID           PRIMARY KEY,
    seller_id    UUID           NOT NULL REFERENCES users (id),
    buyer_id     UUID           NULL REFERENCES users (id),
    name         VARCHAR(140)   NOT NULL,
    description  TEXT           NOT NULL,
    price        NUMERIC(12, 2) NOT NULL,
    location     VARCHAR(120)   NOT NULL,
    image_url    VARCHAR(500)   NOT NULL,
    category     VARCHAR(40)    NOT NULL,
    availability VARCHAR(20)    NOT NULL DEFAULT 'DISPONIBLE',
    version      BIGINT         NOT NULL DEFAULT 0,
    deleted_at   TIMESTAMPTZ    NULL,
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_products_price_positive CHECK (price > 0),
    CONSTRAINT chk_products_category CHECK (
        category IN (
            'TARJETAS_GRAFICAS',
            'PROCESADORES_Y_CPUS',
            'PCS_GAMING_COMPLETAS',
            'MONITORES_Y_PANTALLAS',
            'PERIFERICOS_Y_ACCESORIOS',
            'CONSOLAS_Y_VIDEOJUEGOS',
            'COMPONENTES_Y_ALMACENAMIENTO',
            'OTROS'
        )
    ),
    CONSTRAINT chk_products_availability CHECK (
        availability IN ('DISPONIBLE', 'AGOTADO', 'PROXIMAMENTE')
    )
);

-- Partial indexes targeting active (non-deleted) marketplace listings
CREATE INDEX idx_products_seller_active
    ON products (seller_id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_category_availability_active
    ON products (category, availability)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_price_active
    ON products (price)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_created_at_active
    ON products (created_at DESC)
    WHERE deleted_at IS NULL;

-- 4. Refresh tokens table (SHA-256 hashed opaque tokens with rotation & reuse detection)
CREATE TABLE refresh_tokens (
    id               UUID         PRIMARY KEY,
    user_id          UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash       VARCHAR(64)  NOT NULL UNIQUE,
    family_id        UUID         NOT NULL,
    expires_at       TIMESTAMPTZ  NOT NULL,
    revoked_at       TIMESTAMPTZ  NULL,
    replaced_by_hash VARCHAR(64)  NULL,
    ip_address       VARCHAR(45),
    user_agent       VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family_id ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- 5. Idempotency keys table (Stripe-style deduplication for critical POST requests)
CREATE TABLE idempotency_keys (
    idempotency_key VARCHAR(100) PRIMARY KEY,
    user_id         UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    endpoint        VARCHAR(120) NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    response_status INT          NOT NULL,
    response_body   JSONB        NOT NULL,
    expires_at      TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_idempotency_keys_user_id ON idempotency_keys (user_id);
CREATE INDEX idx_idempotency_keys_expires_at ON idempotency_keys (expires_at);

-- 6. Security audit logs table (traceability for BOLA, reuse detection, auth events)
CREATE TABLE security_audit_logs (
    id         UUID         PRIMARY KEY,
    user_id    UUID         NULL REFERENCES users (id) ON DELETE SET NULL,
    event_type VARCHAR(50)  NOT NULL,
    ip_address VARCHAR(45),
    details    VARCHAR(500),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_security_audit_logs_user_id ON security_audit_logs (user_id);
CREATE INDEX idx_security_audit_logs_event_type ON security_audit_logs (event_type);
CREATE INDEX idx_security_audit_logs_created_at ON security_audit_logs (created_at DESC);
