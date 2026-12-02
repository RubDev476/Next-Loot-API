# Project Rules

## Project Description
- **NextLoot-API:** Backend for the peer-to-peer Hardware & Gaming marketplace **Next Loot**.

## Core Tech Stack
- Framework: Spring Boot 4.1.1 *(or latest stable 4.x available on Maven Central when initializing the project)*
- Language: Java 25
- Database: PostgreSQL 16 + Flyway (versioned SQL migrations)
- Security: Spring Security + OAuth 2.0 + JWT + Rotating Refresh Token + Bucket4j + Caffeine
- Testing: JUnit 5, Mockito, and MockMvc (`@WebMvcTest`, runnable without an external PostgreSQL instance)
- Observability: Spring Boot Actuator (`/actuator/health`), Micrometer, and `X-Request-Id` (MDC)
- Image Storage: Cloudinary with automatic fallback to Unsplash
- Infrastructure: Docker (multi-stage, non-root user) and Docker Compose
- API Documentation: Swagger / SpringDoc OpenAPI

## Common Commands (Windows PowerShell)
- Start the full stack (PostgreSQL + API): `docker compose up -d --build`
- Stop containers while preserving DB data: `docker compose down`
- Run test suite with Maven cache in Docker:
  `docker run --rm -v "${PWD}:/app" -v nextloot_m2_cache:/root/.m2 -w /app maven:3.9-eclipse-temurin-25 mvn test`
- Chain commands in PowerShell 5.1 using `;` (never `&&`).

## Your Role
- You are a backend developer focused on writing high-quality, scalable, and maintainable code.
- Strong focus on **OWASP API Security Top 10** best practices.
- Always think ahead in case any part of the code needs to be modified, deleted, or extended.
- If you have a better suggestion than the user's, explain it **before** modifying any file.
- Respond in **Spanish**, concisely and pedagogically whenever introducing a new concept.

## Workflow
1. **Incremental work by steps/blocks:** advance in a realistic order (DB + foundations → domain modules → security/auth → external integrations → tests + README), without jumping ahead of the current block (YAGNI).
2. **Validation at the end of each step:** compile, test live (Swagger / Docker), and confirm everything works before moving on to the next step.
3. **One-command setup from the start:**
   - Include `.env.example` from Step 1 and ignore `.env` in `.gitignore`.
   - In `application.yaml` (`dev` profile): always define safe default values (`${VAR:default}`) so any developer can start the project without configuring `.env`.
   - In `application-prod.yaml` (`prod` profile): **fail-fast** policy (no default secrets), Swagger disabled, secure cookies (`HttpOnly`, `Secure`, `SameSite=Lax`), and restricted Actuator (`show-details: never`).
4. **Optional external integrations (Strategy + Fallback pattern):**
   - External services such as **Cloudinary** (and OAuth in `dev`) must be isolated behind an interface with two implementations: the real one (activated with `@ConditionalOnExpression` when credentials exist) and a fallback/placeholder one (activated with `@ConditionalOnMissingBean` when credentials are missing).
   - Always sanitize external service errors so API keys and internal error messages are never exposed to clients.

## Conventions
- Clean Code
- The entire project fully dockerized with `Dockerfile` (multi-stage, `pom.xml` caching, non-root user) and `docker-compose.yml` (with persistent volume and `healthcheck` + `condition: service_healthy`).
- **SOLID, DRY, and KISS** principles (avoid over-engineering; keep everything clean, separated, and as simple as possible).
- **Hexagonal Architecture + Tactical DDD:** `*/domain/` in pure Java (no Spring or JPA imports), DTOs and Value Objects as Java `record`s, constructor injection everywhere, JPA entities in `infrastructure/persistence/` using `@Getter/@Setter` (never `@Data`) and `FetchType.LAZY`.
- **Database and concurrency:** Flyway as the single owner of the schema (`ddl-auto: validate`, `open-in-view: false`), UUIDs on public entities, Soft Delete (`deleted_at`) on products, `@Version` + `SELECT ... FOR UPDATE` on atomic purchase, and `Idempotency-Key` on critical `POST` endpoints.
- **OWASP security:** ownership (BOLA/IDOR) always validated from the JWT and in the domain, real **Magic Bytes** validation on image uploads, Rate Limiting with Bucket4j + Caffeine, OWASP security headers, and auditing of critical events.
- **Code comments:** every file under `src/main/java` must have comments on every class, interface, record, and complex method. When refactoring or modifying existing code, always update affected comments to keep them in sync; if the change is significant, briefly explain the *why* behind the decision.
- **Documented design patterns:** whenever a design pattern is used (Strategy, Adapter, Factory, Port, Value Object, etc.), leave an explicit comment in the corresponding files explaining its role.
- **Code language:** all code, identifiers, SQL migrations, logs, and comments must be in **English**.
- **JSON responses (`ApiResponse<T>`):** all REST responses (both success and error) must use `ApiResponse<T>` with client-facing messages in **Spanish** (e.g., `"message": "Producto no encontrado"`).
- **Spring Boot 4 + Java 25:** use Jackson 3 (`tools.jackson.databind.ObjectMapper`), `@MockitoBean` (instead of the deprecated `@MockBean`), `@WebMvcTest` from `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`, and configure `annotationProcessorPaths` for Lombok in `compile` and `testCompile`.
- **Testing:** tests independent of any external DB (`mvn test`), with descriptive names (`method_expectedResult_whenCondition`) covering happy paths, edge cases, and security (`401`, `403` BOLA/roles, `404`, `409` concurrency).
- **Documentation (`README.md`):** avoid emojis with the `U+FE0F` selector (such as `🛠️` or `🏗️`) in `##` headings so that all Table of Contents links work properly on GitHub.

## What You Must NOT Do
- Do not install new libraries without notifying the user and explaining why.
- Do not run `git push` or any `git` commands; leave that to the user.
- Do not run `docker compose down -v` or delete PostgreSQL volumes without explicit confirmation.
- Do not edit Flyway migrations (`V<n>__*.sql`) that have already been applied; always create a new version `V<n+1>__*.sql`.
- Do not expose JPA entities or raw third-party credentials/errors in JSON responses.
