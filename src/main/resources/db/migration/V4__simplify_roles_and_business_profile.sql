-- =============================================================================
-- V4__simplify_roles_and_business_profile.sql
-- 1. Simplifies marketplace roles from ROLE_CLIENTE/ROLE_PROVEEDOR to ROLE_USER
--    + ROLE_ADMIN so every authenticated member can buy and sell seamlessly.
-- 2. Adds optional storefront columns to `users` for EMPRESA accounts with a
--    database-level CHECK constraint enforcing that PARTICULAR users keep NULL
--    business profile fields.
-- =============================================================================

-- 1. Simplify roles
ALTER TABLE user_roles DROP CONSTRAINT chk_user_roles_role;

DELETE FROM user_roles
WHERE role IN ('ROLE_CLIENTE', 'ROLE_PROVEEDOR');

INSERT INTO user_roles (user_id, role)
SELECT id, 'ROLE_USER'
FROM users
ON CONFLICT (user_id, role) DO NOTHING;

ALTER TABLE user_roles
    ADD CONSTRAINT chk_user_roles_role CHECK (role IN ('ROLE_USER', 'ROLE_ADMIN'));

-- 2. Add storefront columns for EMPRESA accounts
ALTER TABLE users
    ADD COLUMN business_description VARCHAR(300) NULL,
    ADD COLUMN business_address     VARCHAR(180) NULL,
    ADD COLUMN business_hours       VARCHAR(120) NULL,
    ADD COLUMN website_url          VARCHAR(255) NULL;

-- 3. Seed realistic storefront info for seeded EMPRESA sellers (guarded by user_type = 'EMPRESA')
UPDATE users
SET business_description = 'Tienda especializada en tarjetas gráficas de gama alta, memorias DDR5 y componentes verificados con garantía directa de 6 meses.',
    business_address     = 'Av. Insurgentes Sur 1450, Local 4, Benito Juárez, CDMX',
    business_hours       = 'Lun-Sáb 10:00 a 20:00',
    website_url          = 'https://nexustech.io'
WHERE id = '11111111-1111-4111-8111-111111111101'
  AND user_type = 'EMPRESA';

UPDATE users
SET business_description = 'Distribuidor de monitores OLED de alta tasa de refresco y periféricos competitivos de esports con pruebas presenciales en sucursal.',
    business_address     = 'Calzada del Valle 400, Local 12, San Pedro Garza García, Monterrey',
    business_hours       = 'Lun-Vie 11:00 a 20:00, Sáb 11:00 a 17:00',
    website_url          = 'https://pixelgear.shop'
WHERE id = '11111111-1111-4111-8111-111111111103'
  AND user_type = 'EMPRESA';

UPDATE users
SET business_description = 'Especialistas en consolas de nueva generación, ediciones de colección y portátiles gaming revisadas con garantía escrita.',
    business_address     = 'Blvd. Bernardo Quintana 7001, Plaza Juriquilla, Querétaro',
    business_hours       = 'Mar-Dom 11:00 a 19:30',
    website_url          = 'https://retrozone.mx'
WHERE id = '11111111-1111-4111-8111-111111111105'
  AND user_type = 'EMPRESA';

-- 4. Enforce DB-level invariant: PARTICULAR accounts must never carry business profile data
ALTER TABLE users
    ADD CONSTRAINT chk_users_business_profile_only_for_empresa CHECK (
        user_type = 'EMPRESA'
        OR (
            business_description IS NULL
            AND business_address IS NULL
            AND business_hours IS NULL
            AND website_url IS NULL
        )
    );
