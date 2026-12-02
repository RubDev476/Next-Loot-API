-- =============================================================================
-- V2__seed_users.sql
-- Seeds the 5 initial marketplace sellers matching General-services mockDB
-- using deterministic RFC-4122 UUIDs so V3__seed_products.sql can reference them.
-- =============================================================================

INSERT INTO users (
    id,
    oauth_provider,
    oauth_provider_id,
    name,
    email,
    phone,
    avatar_url,
    avatar_customized,
    user_type,
    verified,
    profile_completed,
    enabled
) VALUES
(
    '11111111-1111-4111-8111-111111111101',
    'GOOGLE',
    'seed-google-seller-01',
    'Nexus Tech Hardware',
    'contacto@nexustech.io',
    '+52 55 4912 8841',
    'https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=300&q=80',
    TRUE,
    'EMPRESA',
    TRUE,
    TRUE,
    TRUE
),
(
    '11111111-1111-4111-8111-111111111102',
    'GOOGLE',
    'seed-google-seller-02',
    'Alejandro PC Builder',
    'alex.modder@gmail.com',
    '+52 33 1290 4455',
    'https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=300&q=80',
    TRUE,
    'PARTICULAR',
    TRUE,
    TRUE,
    TRUE
),
(
    '11111111-1111-4111-8111-111111111103',
    'GOOGLE',
    'seed-google-seller-03',
    'Pixel Gear Store',
    'soporte@pixelgear.shop',
    '+52 81 8345 7712',
    'https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=300&q=80',
    TRUE,
    'EMPRESA',
    TRUE,
    TRUE,
    TRUE
),
(
    '11111111-1111-4111-8111-111111111104',
    'GOOGLE',
    'seed-google-seller-04',
    'David Hardware & Custom',
    'david.gamer@outlook.com',
    '+52 55 6734 9918',
    'https://images.unsplash.com/photo-1492562080023-ab3db95bfbce?auto=format&fit=crop&w=300&q=80',
    TRUE,
    'PARTICULAR',
    TRUE,
    TRUE,
    TRUE
),
(
    '11111111-1111-4111-8111-111111111105',
    'GOOGLE',
    'seed-google-seller-05',
    'Retro & Next-Gen Zone',
    'ventas@retrozone.mx',
    '+52 44 2198 3340',
    'https://images.unsplash.com/photo-1472099645785-5658abf4ff4e?auto=format&fit=crop&w=300&q=80',
    TRUE,
    'EMPRESA',
    TRUE,
    TRUE,
    TRUE
);

INSERT INTO user_roles (user_id, role) VALUES
('11111111-1111-4111-8111-111111111101', 'ROLE_CLIENTE'),
('11111111-1111-4111-8111-111111111101', 'ROLE_PROVEEDOR'),
('11111111-1111-4111-8111-111111111102', 'ROLE_CLIENTE'),
('11111111-1111-4111-8111-111111111102', 'ROLE_PROVEEDOR'),
('11111111-1111-4111-8111-111111111103', 'ROLE_CLIENTE'),
('11111111-1111-4111-8111-111111111103', 'ROLE_PROVEEDOR'),
('11111111-1111-4111-8111-111111111104', 'ROLE_CLIENTE'),
('11111111-1111-4111-8111-111111111104', 'ROLE_PROVEEDOR'),
('11111111-1111-4111-8111-111111111105', 'ROLE_CLIENTE'),
('11111111-1111-4111-8111-111111111105', 'ROLE_PROVEEDOR');
