# Next Loot — Marketplace Hardware & Gaming API

Backend REST API para **Next Loot**, un marketplace peer-to-peer especializado en **Hardware y Gaming** (tarjetas gráficas, procesadores, monitores, periféricos y componentes de PC). Diseñado con **Arquitectura Hexagonal (Ports & Adapters)** y **DDD Táctico**, integra autenticación *stateless* con **Google OAuth 2.0 + JWT + Refresh Token rotativo con *Reuse Detection***, catálogo paginado dinámico, bloqueo optimista (`@Version`), idempotencia estilo Stripe (`Idempotency-Key`), subida de imágenes a **Cloudinary** con validación real de **Magic Bytes** y fallback automático, observabilidad con **Actuator / Prometheus** y migraciones versionadas con **Flyway**.

---

## 📌 Tabla de Contenidos

- [Enlaces Rápidos](#-enlaces-rápidos)
- [Notas Previas](#-notas-previas)
- [Stack Tecnológico](#-stack-tecnológico)
- [Arquitectura (Hexagonal y DDD Táctico)](#-arquitectura-hexagonal-y-ddd-táctico)
- [Seguridad, OAuth 2.0 y OWASP API Top 10](#-seguridad-oauth-20-y-owasp-api-top-10)
- [Contrato JSON Unificado y Endpoints](#-contrato-json-unificado-y-endpoints)
- [Base de Datos y Migraciones Flyway](#-base-de-datos-y-migraciones-flyway)
- [Instalación y Ejecución Rápida (Docker)](#-instalación-y-ejecución-rápida-docker)
- [Pruebas Automatizadas](#-pruebas-automatizadas)

---

## 🔗 Enlaces Rápidos

- **Repositorio Frontend (Next.js):** https://github.com/RubDev476/General-services
- **Demo Frontend:** https://g-services.vercel.app/

## 🧭 Notas Previas

- **Arranque en un comando:** Docker Compose levanta PostgreSQL 16 y la API de Spring Boot; **Flyway** crea automáticamente el esquema (`V1`–`V4`) y siembra 5 vendedores iniciales y 15 productos de hardware distribuidos en las 8 categorías del marketplace.
- **Imágenes sin configuración obligatoria:** Si no se definen credenciales de **Cloudinary** en `.env`, el backend activa automáticamente un adaptador *fallback* (`PlaceholderImageStorageAdapter`) que valida los **Magic Bytes** reales (JPEG, PNG o WebP, máx. 5 MB) y asigna una imagen de Unsplash. Con credenciales válidas, organiza automáticamente los archivos en `<CLOUDINARY_FOLDER>/avatars` y `<CLOUDINARY_FOLDER>/products` sobrescribiendo el mismo `public_id` para evitar archivos huérfanos.
- **Google OAuth 2.0 opcional en `dev` (Strategy + Fallback):** Si `GOOGLE_CLIENT_ID` y `GOOGLE_CLIENT_SECRET` están vacíos en desarrollo, la API arranca sin errores exponiendo el endpoint temporal `POST /api/v1/auth/dev-login` (exclusivo del perfil `dev`). En cuanto se configuran credenciales de Google y se reinicia el contenedor, se activa automáticamente `GET /oauth2/authorization/google`.
- **Perfiles `dev` y `prod`:** El perfil `dev` ofrece valores por defecto seguros y Swagger UI habilitado. El perfil `prod` aplica política *fail-fast* (impide el arranque si falta algún secreto obligatorio), desactiva Swagger y `dev-login`, exige cookies `Secure=true` sobre HTTPS y restringe `/actuator/metrics` y `/actuator/prometheus` exclusivamente a `ROLE_ADMIN`.

## 🛠 Stack Tecnológico

| Categoría | Tecnologías |
| --- | --- |
| **Core** | Java 25, Spring Boot 4.1.1, Spring Web MVC, Spring Data JPA (Hibernate 7), Jackson 3, Jakarta Bean Validation |
| **Seguridad y Auth** | Spring Security 7 (*stateless*), OAuth 2.0 Client (Google), Nimbus JOSE+JWT 10 (`HS256`), Refresh Token rotativo SHA-256 |
| **Rate Limiting** | Bucket4j 8.21 + Caffeine Cache (máx. 10 000 IPs, TTL 15 min, cubetas separadas para Auth y API) |
| **Base de Datos** | PostgreSQL 16, Flyway (`flyway-database-postgresql`) con migraciones SQL versionadas (`ddl-auto: validate`, `open-in-view: false`) |
| **Almacenamiento** | Cloudinary HTTP5 SDK 2.3.2 + validación binaria de Magic Bytes + fallback automático a Unsplash |
| **Observabilidad** | Spring Boot Actuator (`liveness` / `readiness`), Micrometer Prometheus, SLF4J MDC (`X-Request-Id`) y auditoría SQL |
| **Documentación** | SpringDoc OpenAPI 3.1 (Swagger UI con esquema Bearer JWT y acceso directo a Google OAuth 2.0) |
| **Infraestructura** | Docker (build multi-stage con caché BuildKit y usuario no-root `appuser`) & Docker Compose (Adminer opcional) |
| **Testing** | JUnit 5, Mockito, Spring MockMvc (`@WebMvcTest`), `ApplicationContextRunner` y test de pureza hexagonal |

## 📂 Arquitectura (Hexagonal y DDD Táctico)

El proyecto sigue un **monolito modular hexagonal** dividido por contextos acotados (`auth`, `user`, `product`, `shared`). Todos los paquetes `*/domain/` son **Java puro**, completamente libres de imports de Spring, JPA, Hibernate o Servlet (regla garantizada automáticamente por `HexagonalArchitectureTest`):

```text
NextLoot-API/
├── Dockerfile                              # Multi-stage (Maven JDK 25 -> JRE 25, caché BuildKit, usuario no-root)
├── docker-compose.yml                      # PostgreSQL 16 (volumen persistente + healthcheck) + API + Adminer (--profile tools)
├── .env.example                            # Plantilla de variables de entorno (cero secretos reales)
└── src/
    ├── main/
    │   ├── java/com/rubdev476/nextloot/
    │   │   ├── auth/
    │   │   │   ├── domain/                 # RefreshToken, AuthenticatedPrincipal, IssuedSession, Ports (Java puro)
    │   │   │   ├── application/            # IssueSessionUseCase, RefreshSessionUseCase, LogoutUseCase, AuthSessionView
    │   │   │   └── infrastructure/         # jwt/ (Nimbus HS256), oauth2/ (Google + cookie HMAC), persistence/, web/
    │   │   ├── user/
    │   │   │   ├── domain/                 # User, BusinessProfile, OAuthUserProfile, Role, UserType, AuthProvider, Port
    │   │   │   ├── application/            # GetUserProfile, UpdateOwnProfile, UpdateAvatar, ProvisionOAuthUser
    │   │   │   └── infrastructure/         # persistence/ (UserJpaEntity + Adapter), web/ (UserController + DTOs)
    │   │   ├── product/
    │   │   │   ├── domain/                 # Product, Money, ProductCategory, ProductAvailability, SearchCriteria, Port
    │   │   │   ├── application/            # SearchProducts, GetProduct, CreateProduct, UpdateProduct, DeleteProduct
    │   │   │   └── infrastructure/         # persistence/ (ProductJpaEntity @Version + Specification), web/ (ProductController)
    │   │   └── shared/
    │   │       ├── domain/                 # Jerarquía DomainException, ImageStoragePort, IdempotencyPort, SecurityAuditPort
    │   │       └── infrastructure/         # config/ (OpenApi), idempotency/, observability/, security/, storage/, web/
    │   └── resources/
    │       ├── application.yaml            # Configuración base / perfil dev con defaults seguros
    │       ├── application-prod.yaml       # Perfil producción fail-fast (sin defaults de secretos, Swagger off)
    │       └── db/migration/               # V1 (schema), V2 (seed users), V3 (seed products), V4 (roles + business profile)
    └── test/
        └── java/com/rubdev476/nextloot/    # 24 suites automatizadas (111 tests, sin dependencia de PostgreSQL externo)
```

### Patrones de Diseño Documentados

| Patrón | Rol e Implementación en NextLoot API |
| --- | --- |
| **Ports & Adapters (Hexagonal)** | Puertos en `*/domain/*Port.java` implementados por adaptadores intercambiables en `infrastructure/`. |
| **Strategy + Fallback** | `ImageStoragePort` (Cloudinary / Unsplash), `OAuth2ClientConfig` (Google OAuth / `dev-login`) y `OAuthUserInfoExtractor` (extensible a Facebook sin modificar handlers). |
| **Value Object** | `Money`, `BusinessProfile`, `OAuthUserProfile`, `ImageUploadRequest` y `ProductSearchCriteria` como Java `record` inmutables con validación de invariantes. |
| **Factory Method** | `User.registerFromOAuth`, `User.reconstitute`, `Product.create` y `RefreshToken.issue` encapsulando creación consistente. |
| **Chain of Responsibility** | Filtros servlet encadenados: `CorrelationIdFilter` → `RateLimitFilter` → `JwtAuthenticationFilter`. |
| **Facade** | `BusinessMetrics` encapsulando contadores Micrometer/Prometheus de negocio y seguridad. |

## 🔐 Seguridad, OAuth 2.0 y OWASP API Top 10

### Flujo de Autenticación (OAuth 2.0 + Refresh Token Rotativo)

El backend opera 100 % **stateless** (`SessionCreationPolicy.STATELESS`) y **nunca expone JWT ni Refresh Tokens en la URL**:

1. **Inicio de sesión (`GET /oauth2/authorization/google`):** el navegador inicia el flujo *Authorization Code* con Google. El backend guarda el `state` y `nonce` OIDC en una cookie temporal `HttpOnly` (`nextloot_oauth2_auth_req`, TTL 3 min) serializada en JSON y **firmada con HMAC-SHA256** (sin `HttpSession` ni deserialización Java nativa).
2. **Callback y provisión (`GET /login/oauth2/code/google`):** `GoogleOAuthUserInfoExtractor` valida que `email_verified = true`, `ProvisionOAuthUserUseCase` crea o actualiza al usuario respetando la política híbrida de avatar (`avatarCustomized`) y bloqueando colisiones entre proveedores, e `IssueSessionUseCase` emite la sesión.
3. **Entrega segura de sesión:** el backend guarda en PostgreSQL únicamente el hash **SHA-256** del Refresh Token opaco (256 bits) asociado a un `family_id`, coloca el Refresh Token en la cookie `HttpOnly` (`nextloot_refresh_token`, restringida a `Path=/api/v1/auth`, `SameSite=Lax`, `Secure=true` en `prod`) y redirige al frontend a `/auth/callback?status=success&profileCompleted=<true|false>`.
4. **Obtención y rotación (`POST /api/v1/auth/refresh`):** el frontend llama a `/refresh` (el navegador envía la cookie automáticamente). El backend rota el token (`R1 → R2` dentro de la misma `family_id`), marca `R1` como usado y devuelve un **Access Token JWT `HS256` (15 min)** que el frontend mantiene solo en memoria.
5. **Detección de robo (*Reuse Detection*):** si un atacante o cliente reenvía un Refresh Token ya rotado o revocado, el backend revoca inmediatamente **toda la `family_id`** en una transacción independiente (`REQUIRES_NEW`), limpia la cookie (`Max-Age=0`), incrementa `nextloot_auth_refresh_reuse_total`, registra `REFRESH_TOKEN_REUSE_DETECTED` en `security_audit_logs` y responde `401`.
6. **Cierre de sesión real (`POST /api/v1/auth/logout`):** revoca toda la familia de Refresh Tokens en PostgreSQL, registra `LOGOUT` en auditoría y expira la cookie en el navegador (`Max-Age=0`).

### Matriz de Roles y Acceso

| Acción / Módulo | Público | `ROLE_USER` | `ROLE_ADMIN` |
| --- | :---: | :---: | :---: |
| Explorar catálogo disponible y detalle de productos (`/api/v1/products`) | ✅ | ✅ | ✅ |
| Ver perfil público y productos de un vendedor (`/api/v1/users/{id}`) | ✅ | ✅ | ✅ |
| Gestionar perfil propio, onboarding y avatar (`/api/v1/users/me/**`) | ❌ | ✅ | ✅ |
| Publicar productos (`POST /api/v1/products`) y ver inventario propio | ❌ | ✅ | ✅ |
| Editar, cambiar imagen o eliminar productos **propios** (validación BOLA) | ❌ | ✅ | ✅ |
| Consultar métricas Prometheus / Actuator en producción (`/actuator/prometheus`) | ❌ | ❌ | ✅ |

### Mitigaciones OWASP API Security Top 10

| Riesgo OWASP | Control Implementado |
| --- | --- |
| **API1: BOLA / IDOR** | El usuario autenticado se resuelve siempre desde el JWT (`SecurityContextCurrentUserProvider`). Mutaciones validan `product.assertOwnedBy(actorId)`, incrementan `nextloot_security_bola_blocked_total` y auditan `OWNERSHIP_VIOLATION` en `REQUIRES_NEW`. |
| **API2: Broken Authentication** | JWT `HS256` de 15 min (bloquea `alg:none`, exige clave de 32+ bytes *fail-fast*); Refresh Token opaco hasheado con SHA-256; rotación obligatoria con *Reuse Detection*; `email_verified=true` obligatorio en Google OAuth. |
| **API3: Property Level Auth** | Entidades JPA nunca expuestas en JSON; DTOs `record` con Bean Validation; `ROLE_ADMIN` no autoasignable; `businessProfile` prohibido en `PARTICULAR` (dominio + `CHECK` en BD). |
| **API4: Resource Consumption** | Rate Limiting con **Bucket4j + Caffeine** con cubetas independientes para Auth (`/api/v1/auth/**`, `/oauth2/**`) y API general (`/api/v1/**`); paginación acotada (`size <= 50`); límite real de 5 MB en imágenes y `max-swallow-size: 20MB`. |
| **API5: Function Level Auth** | Orden estricto de rutas en `SecurityConfig` (`/users/me/**` antes de `GET /users/*`); métricas Actuator restringidas a `ROLE_ADMIN` en `prod`. |
| **API8: Misconfiguration** | Cabeceras OWASP (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `HSTS`, `CSP`); CORS por lista blanca; perfil `prod` *fail-fast*; Magic Bytes reales y cookie OAuth2 firmada HMAC sin deserialización Java. |

## 📡 Contrato JSON Unificado y Endpoints

Todas las respuestas REST (tanto exitosas `200`/`201` como errores `400`, `401`, `403`, `404`, `409`, `413`, `429`, `500`) comparten el envoltorio `ApiResponse<T>` con mensajes orientados al cliente en español:

```json
{
  "error": false,
  "message": "Producto obtenido exitosamente",
  "path": "/api/v1/products/22222222-2222-4222-8222-222222222201",
  "status": 200,
  "data": {
    "id": "22222222-2222-4222-8222-222222222201",
    "name": "NVIDIA GeForce RTX 4070 Ti Super",
    "price": 749.00,
    "location": "CDMX",
    "category": "TARJETAS_GRAFICAS",
    "availability": "DISPONIBLE",
    "version": 0
  }
}
```

### Auth y OAuth 2.0

| Método | Ruta | Acceso | Descripción |
| --- | --- | --- | --- |
| `GET` | `/api/v1/auth/providers` | Público | Informa si Google OAuth 2.0 y `dev-login` están habilitados en tiempo de ejecución |
| `GET` | `/oauth2/authorization/google` | Público (navegador) | Inicia el flujo Google OAuth 2.0 (activo si existen credenciales) |
| `POST` | `/api/v1/auth/dev-login` | Público (`dev` únicamente) | Emite Access JWT + cookie `HttpOnly` para cualquier usuario sembrado en desarrollo |
| `POST` | `/api/v1/auth/refresh` | Cookie `HttpOnly` | Rota el Refresh Token, ejecuta *Reuse Detection* y devuelve un nuevo Access JWT |
| `POST` | `/api/v1/auth/logout` | Cookie / JWT | Revoca la familia de Refresh Tokens en PostgreSQL y limpia la cookie (`Max-Age=0`) |

### Users

| Método | Ruta | Acceso | Descripción |
| --- | --- | --- | --- |
| `GET` | `/api/v1/users/{id}` | Público | Perfil público de un vendedor (con `businessProfile` si es `EMPRESA`) y conteo de productos activos |
| `GET` | `/api/v1/users/me` | JWT Bearer | Perfil privado completo, roles y bandera `profileCompleted` |
| `PATCH` | `/api/v1/users/me` | JWT Bearer | Actualiza nombre, teléfono, `userType` (`PARTICULAR`/`EMPRESA`) y `businessProfile` |
| `PUT` | `/api/v1/users/me/avatar` | JWT Bearer | Sube foto de perfil multipart validando Magic Bytes reales (JPEG/PNG/WebP, máx. 5 MB) |

### Products

| Método | Ruta | Acceso | Descripción |
| --- | --- | --- | --- |
| `GET` | `/api/v1/products` | Público | Catálogo paginado de artículos `DISPONIBLE` (`q`, `category`, `minPrice`, `maxPrice`, `sellerId`, `sort`, `page`, `size <= 50`) |
| `GET` | `/api/v1/products/{id}` | Público | Detalle de un producto activo (incluye `AGOTADO` y `PROXIMAMENTE`) con datos públicos del vendedor |
| `GET` | `/api/v1/users/{id}/products` | Público | Listado de publicaciones disponibles de un vendedor específico |
| `GET` | `/api/v1/users/me/products` | JWT Bearer | Todas las publicaciones no eliminadas del usuario autenticado |
| `POST` | `/api/v1/products` | JWT Bearer | Publica un producto multipart con imagen; admite cabecera opcional `Idempotency-Key` |
| `PATCH` | `/api/v1/products/{id}` | JWT Bearer (Dueño) | Edita parcialmente un producto propio validando BOLA y concurrencia optimista (`expectedVersion`) |
| `PUT` | `/api/v1/products/{id}/image` | JWT Bearer (Dueño) | Reemplaza la imagen del producto validando BOLA y Magic Bytes |
| `DELETE` | `/api/v1/products/{id}` | JWT Bearer (Dueño) | Aplica Soft Delete (`deleted_at = NOW()`) validando BOLA |

### Observabilidad

| Método | Ruta | Acceso | Descripción |
| --- | --- | --- | --- |
| `GET` | `/actuator/health` | Público | Sondas de salud (`liveness` y `readiness` con chequeo de PostgreSQL; `show-details: never` en `prod`) |
| `GET` | `/actuator/prometheus` | Público en `dev` / `ROLE_ADMIN` en `prod` | Métricas JVM, HTTP y contadores de negocio/seguridad (`nextloot_*`) |

## 💾 Base de Datos y Migraciones Flyway

Flyway es el único responsable de evolucionar el esquema (`ddl-auto: validate`):

| Migración | Descripción |
| --- | --- |
| `V1__create_schema.sql` | Crea las 6 tablas base con UUIDs e índices: `users`, `user_roles`, `products` (con `version` y `deleted_at`), `refresh_tokens`, `idempotency_keys` (`JSONB`) y `security_audit_logs` |
| `V2__seed_users.sql` | Siembra 5 vendedores iniciales (`contacto@nexustech.io`, `alex.modder@gmail.com`, etc.) con UUIDs determinísticos |
| `V3__seed_products.sql` | Siembra 15 productos de hardware y gaming distribuidos en las 8 categorías del marketplace |
| `V4__simplify_roles_and_business_profile.sql` | Consolida roles a `ROLE_USER` / `ROLE_ADMIN` y agrega columnas comerciales con la restricción `chk_users_business_profile_only_for_empresa` |

## 🚀 Instalación y Ejecución Rápida (Docker)

### Requisitos
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (con Docker Compose v2)

### 1. Clonar el repositorio

```bash
git clone https://github.com/RubDev476/NextLoot-API.git
cd NextLoot-API
```

### 2. (Opcional) Configurar variables de entorno

Puedes levantar el proyecto directamente con los valores seguros de desarrollo o crear tu propio `.env` a partir de la plantilla:

```bash
cp .env.example .env
```

> **Integraciones opcionales en `dev`:**
> - **Cloudinary:** si dejas vacías `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY` y `CLOUDINARY_API_SECRET`, la API usa el fallback de Unsplash. Con credenciales válidas, sube y sobrescribe automáticamente bajo `<CLOUDINARY_FOLDER>/avatars` y `<CLOUDINARY_FOLDER>/products`.
> - **Google OAuth 2.0:** si dejas vacías `GOOGLE_CLIENT_ID` y `GOOGLE_CLIENT_SECRET`, la API arranca usando `POST /api/v1/auth/dev-login`. Para activar Google real, crea un cliente web en Google Cloud Console con URI de redirección `http://localhost:8080/login/oauth2/code/google` y agrega las variables a `.env`.

### 3. Levantar con Docker Compose

```bash
docker compose up -d --build
```

Al finalizar el arranque:
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Catálogo público:** http://localhost:8080/api/v1/products
- **Google OAuth 2.0** *(si hay credenciales)*: http://localhost:8080/oauth2/authorization/google

**Prueba rápida en Swagger (`dev`):**
1. Ejecuta `POST /api/v1/auth/dev-login` con `{"email": "contacto@nexustech.io"}` (o inicia sesión con Google y llama a `POST /api/v1/auth/refresh`).
2. Copia el `accessToken`, haz clic en **Authorize** arriba a la derecha y pégalo para probar todos los endpoints protegidos.
3. **Con Google OAuth 2.0 real:** configura `GOOGLE_CLIENT_ID` y `GOOGLE_CLIENT_SECRET` en `.env`, reinicia con `docker compose up -d`, abre `http://localhost:8080/oauth2/authorization/google` en el navegador y al regresar llama a `POST /api/v1/auth/refresh` en Swagger para obtener tu JWT.

**Comandos útiles adicionales:**

```bash
# Detener contenedores conservando los datos de PostgreSQL
docker compose down

# Levantar Adminer opcional para explorar la base de datos en http://localhost:8081
docker compose --profile tools up -d adminer
```

### Variables de Entorno y Modo Producción (`SPRING_PROFILES_ACTIVE=prod`)

En producción establece `SPRING_PROFILES_ACTIVE=prod`. El perfil aplica política *fail-fast* (sin secretos por defecto), deshabilita Swagger UI y `dev-login`, fuerza cookies `Secure=true` y protege Actuator con `ROLE_ADMIN`:

| Variable | Perfil `dev` (default) | Perfil `prod` | Descripción |
| --- | --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Defaults locales de Compose | **Obligatorias** | Conexión a PostgreSQL 16 |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | **Obligatoria** | Lista blanca de orígenes frontend separados por coma |
| `JWT_SECRET` | Secreto dev de 62 bytes | **Obligatoria (>=32 bytes)** | Clave HMAC-SHA256 para JWT y firma de cookie OAuth2 |
| `COOKIE_SECURE` | `false` | `true` (fijo) | Exige HTTPS en cookies `HttpOnly` |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Vacías (fallback `dev-login`) | **Obligatorias** | Credenciales de cliente web OAuth 2.0 de Google |
| `OAUTH2_FRONTEND_CALLBACK_URL` | `http://localhost:3000/auth/callback` | **Obligatoria** | URL del frontend para el redirect post-OAuth |
| `CLOUDINARY_CLOUD_NAME`, `API_KEY`, `API_SECRET` | Vacías (fallback Unsplash) | Opcional | Credenciales de Cloudinary |
| `CLOUDINARY_FOLDER` | `nextloot` | Personalizable | Carpeta raíz en Cloudinary (`avatars/` y `products/`) |
| `METRICS_PUBLIC` | `true` | `false` (`ROLE_ADMIN`) | Controla el acceso a `/actuator/metrics` y `/actuator/prometheus` |

## 🧪 Pruebas Automatizadas

La suite está diseñada para ejecutarse de forma rápida y **sin depender de una base de datos PostgreSQL externa** (tests puros de dominio, mocks unitarios con Mockito, `@WebMvcTest` y `ApplicationContextRunner`):

```powershell
# Con Docker (usa volumen caché para no re-descargar dependencias en cada ejecución)
docker run --rm -v "${PWD}:/app" -v nextloot_m2_cache:/root/.m2 -w /app maven:3.9-eclipse-temurin-25 mvn test
```

### Cobertura de la Suite (**111 tests en 24 suites — 0 errores**)

| Módulo / Grupo de Suites | Tests | Qué valida |
| --- | :---: | --- |
| `HexagonalArchitectureTest` | 1 | Garantiza 0 imports de Spring, JPA, Hibernate o Servlet en todos los paquetes `*/domain/` |
| **Auth, JWT y OAuth 2.0** (7 suites) | 33 | Firma/verificación HS256, bloqueo `alg:none`, secreto <32 bytes, rotación y *Reuse Detection*, logout, extractor Google (`email_verified`), cookie OAuth2 firmada HMAC, handlers success/failure, Strategy + Fallback OAuth2 y MVC de `AuthController` |
| **Seguridad y Rate Limiting** (2 suites) | 10 | `SecurityMvcTest` (`401`/`200`/`403`, orden `/users/me` vs `/users/{id}`, cabeceras OWASP, `/actuator/prometheus`) y `RateLimitFilterTest` (`429`, cubetas Auth vs API, omisión de `OPTIONS`) |
| **Users** (3 suites) | 19 | Invariantes de dominio (`User`, `BusinessProfile`), bloqueo de colisión cross-provider, onboarding, actualización de avatar y MVC (`200`/`400`/`404`) |
| **Products** (3 suites) | 22 | Invariantes de `Product`/`Money`, creación con métricas, Soft Delete, bloqueo BOLA (`403` + auditoría), paginación acotada (`size <= 50`), omisión de `seller` en endpoints propios y conflictos `409` (`@Version` e `Idempotency-Key`) |
| **Almacenamiento e Imágenes** (3 suites) | 11 | Validación binaria de Magic Bytes (JPEG/PNG/WebP), límite de 5 MB (`413`), fallback de Unsplash y selección condicional Strategy + Fallback de Cloudinary |
| **Idempotencia, Observabilidad y Web** (5 suites) | 15 | Deduplicación SHA-256 estilo Stripe (`Idempotency-Key`), `X-Request-Id` en MDC, contadores `BusinessMetrics`, `GlobalExceptionHandler` y `ErrorResponseWriter` |
