# Spring Security Project

A hands-on reference implementation of **Spring Security 7 on Spring Boot 4** for a stateless REST API:
database-backed users, role- and permission-based authorization, ownership rules, and JWT authentication with
short-lived access tokens, rotating refresh tokens and instant revocation.

> The business endpoints in this repository (a small school/student/profile API) only exist to have something to
> protect. This README is about **how the security works**.

---

## Contents

1. [Tech stack](#tech-stack)
2. [Architecture at a glance](#architecture-at-a-glance)
3. [The security filter chain](#the-security-filter-chain)
4. [Authentication](#authentication)
   - [Users, passwords and authorities](#users-passwords-and-authorities)
   - [Login – `POST /login`](#login--post-login)
   - [Calling the API with an access token](#calling-the-api-with-an-access-token)
   - [Refresh token rotation and reuse detection](#refresh-token-rotation-and-reuse-detection)
   - [Logout and instant revocation](#logout-and-instant-revocation)
5. [Authorization](#authorization)
   - [Roles and permissions model](#roles-and-permissions-model)
   - [Method security with `@Can…` annotations](#method-security-with-can-annotations)
   - [Ownership rules](#ownership-rules)
6. [Errors: where 401 and 403 come from](#errors-where-401-and-403-come-from)
7. [Account lifecycle](#account-lifecycle)
8. [Configuration and secrets](#configuration-and-secrets)
9. [Running it](#running-it)
10. [Testing the security](#testing-the-security)
11. [How to protect a new endpoint](#how-to-protect-a-new-endpoint)
12. [Code map](#code-map)
13. [Roadmap](#roadmap)

---

## Tech stack

| | |
|---|---|
| Runtime | Java 25 |
| Framework | Spring Boot 4.2 · Spring Framework 7 · **Spring Security 7** |
| Persistence | Spring Data JPA / Hibernate 7 · PostgreSQL · Flyway migrations (`ddl-auto=validate`) |
| Tokens | JJWT 0.13 (HMAC-SHA256) |
| Passwords | BCrypt |
| Tests | JUnit 5 · Mockito · `@WebMvcTest` + Spring Security Test · Postman collection |

---

## Architecture at a glance

```mermaid
flowchart LR
    C[Client] -->|POST /login<br/>username + password| L[Login filter]
    L -->|AuthenticationManager| P[DaoAuthenticationProvider]
    P --> U[DatabaseUserDetailsService] --> DB[(PostgreSQL<br/>users, roles,<br/>permissions)]
    P -->|BCrypt check| L
    L -->|access JWT 15 min<br/>+ refresh token 7 days| C

    C -->|GET /api…<br/>Authorization: Bearer JWT| V[JwtTokenVerifier]
    V -->|signature, expiry,<br/>token_version| SC[SecurityContext]
    SC --> A[AuthorizationFilter<br/>authenticated?]
    A --> M["@PreAuthorize / @Can…<br/>permission + ownership"]
    M --> CT[Controller]

    C -->|POST /auth/refresh| R[AuthController + RefreshTokenService]
    R -->|rotate, detect reuse| DB
```

Key design decisions:

| Decision | Why |
|---|---|
| **Stateless** (`SessionCreationPolicy.STATELESS`), no HTTP session | Every request carries its own credentials; scales horizontally |
| **CSRF disabled** | Tokens travel in the `Authorization` header, not cookies, so CSRF does not apply |
| **Short JWT + opaque refresh token** | JWT is checked without a DB call; the refresh token is long-lived but revocable and single-use |
| **Permissions, not roles, in code** | Roles are just bundles of permissions stored in the DB; code asks "may this user *do X*?" |
| **`token_version` on the user** | Lets the server invalidate already-issued JWTs immediately |
| **Deny by default** | `anyRequest().authenticated()` plus a permission annotation on every endpoint |

---

## The security filter chain

Defined in [`config/SecurityConfig`](src/main/java/com/example/jpa/config/SecurityConfig.java):

```java
http
    .csrf(csrf -> csrf.disable())
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(auth -> auth
        .requestMatchers("/", "/index", "/css/**", "/js/**", "/error").permitAll()
        .requestMatchers(HttpMethod.POST, "/auth/refresh", "/auth/logout").permitAll()
        .anyRequest().authenticated())
    .authenticationProvider(daoAuthenticationProvider())          // DB users + BCrypt
    .addFilter(new JwtUsernameAndPasswordAuthenticationFilter(…)) // POST /login
    .addFilterAfter(new JwtTokenVerifier(…), UsernamePasswordAuthenticationFilter.class)
    .httpBasic(Customizer.withDefaults());                        // kept for local testing
```

What a request passes through, in order:

```mermaid
flowchart TD
    A[SecurityContextHolderFilter] --> B{"POST /login?"}
    B -- yes --> L["JwtUsernameAndPasswordAuthenticationFilter<br/>reads JSON credentials → AuthenticationManager<br/>success: writes tokens, request ends here<br/>failure: 401"]
    B -- no --> V{"Authorization: Bearer …?"}
    V -- yes --> J["JwtTokenVerifier<br/>verify signature + expiry + token_version<br/>valid → SecurityContext = user + authorities<br/>invalid → 401 JSON, request ends"]
    V -- no --> BA["BasicAuthenticationFilter<br/>(only if Authorization: Basic …)"]
    J --> X[ExceptionTranslationFilter]
    BA --> X
    X --> Z["AuthorizationFilter<br/>public URL or authenticated? else 401"]
    Z --> D[DispatcherServlet]
    D --> MS["Method security interceptor<br/>@PreAuthorize / @Can… → else 403"]
    MS --> C[Controller]
```

Both custom filters are **not** `@Component`s. They are created in `SecurityConfig` and added to the chain there;
as beans, Spring Boot would also register them as plain servlet filters and they would run twice.

---

## Authentication

### Users, passwords and authorities

```mermaid
erDiagram
    app_user ||--o{ user_role : has
    app_role ||--o{ user_role : ""
    app_role ||--o{ role_permission : grants
    app_permission ||--o{ role_permission : ""
    app_user ||--o{ user_permission : "extra grants"
    app_permission ||--o{ user_permission : ""
    app_user ||--o{ refresh_token : owns
```

- Passwords are stored as **BCrypt** hashes (`PasswordConfig`).
- `DaoAuthenticationProvider` asks `DatabaseUserDetailsService` for the user, which delegates to a pluggable
  `SecurityUserDao` (`@Qualifier("postgres")` → `JpaSecurityUserDao`), so the user store can be swapped.
- The user's **authorities** are built from the database:

  ```
  authorities = { "ROLE_" + each role }
              ∪ { every permission of every role }
              ∪ { permissions granted directly to the user }
  e.g. ADMINTRAINEE → ROLE_ADMINTRAINEE, student:read, course:read, student_profile:read, student_profile:update
  ```

- `SecurityUser` (the `UserDetails`) carries `enabled`, `accountNonLocked`, `accountNonExpired`,
  `credentialsNonExpired`; disabled users cannot log in.

### Login – `POST /login`

[`JwtUsernameAndPasswordAuthenticationFilter`](src/main/java/com/example/jpa/auth/login/JwtUsernameAndPasswordAuthenticationFilter.java)
extends Spring's `UsernamePasswordAuthenticationFilter`:

```mermaid
sequenceDiagram
    participant C as Client
    participant F as JwtUsernameAndPasswordAuthenticationFilter
    participant AM as AuthenticationManager
    participant P as DaoAuthenticationProvider
    participant DB as PostgreSQL
    C->>F: POST /login {"username","password"}
    F->>F: attemptAuthentication(): JSON → UsernamePasswordAuthenticationToken.unauthenticated
    F->>AM: authenticate(token)
    AM->>P: authenticate
    P->>DB: load user + roles + permissions
    P->>P: BCrypt.matches(raw, hash), account enabled?
    alt bad credentials / disabled
        P-->>F: AuthenticationException
        F-->>C: 401
    else ok
        P-->>F: authenticated token + authorities
        F->>F: successfulAuthentication(): JwtService.createAccessToken(...)
        F->>DB: RefreshTokenService.issueForUsername() – store SHA-256 hash
        F-->>C: 200 {accessToken, refreshToken, tokenType:"Bearer", expiresIn:900}<br/>Cache-Control: no-store
    end
```

The **access token** (JWT, HS256) contains:

| Claim | Example | Used for |
|---|---|---|
| `sub` | `riya@example.com` | who the caller is |
| `authorities` | `["ROLE_STUDENT","student:read",…]` | permission checks, no DB call |
| `ver` | `3` | instant revocation (compared with `app_user.token_version`) |
| `iat`, `exp` | issued / expires (15 min) | expiry |

The **refresh token** is *not* a JWT: 256 random bits, Base64url. Only its SHA-256 hash is stored (`refresh_token`
table), so a database leak doesn't expose usable tokens.

### Calling the API with an access token

[`JwtTokenVerifier`](src/main/java/com/example/jpa/auth/jwt/JwtTokenVerifier.java) (`OncePerRequestFilter`):

1. No `Authorization: Bearer …` header → do nothing (public URLs and Basic auth still work).
2. `Jwts.parser().verifyWith(key).build().parseSignedClaims(token)` – checks **signature** and **expiry**.
3. Compares the `ver` claim with the user's current `token_version` (cached for 10 s in `TokenVersionService`).
   A disabled or locked user always fails this check.
4. Valid → puts `UsernamePasswordAuthenticationToken(sub, authorities)` into a fresh `SecurityContext`
   **for this request only**.
5. Expired / tampered / wrong key / revoked → `401` JSON and the request stops.

### Refresh token rotation and reuse detection

[`RefreshTokenService`](src/main/java/com/example/jpa/auth/token/RefreshTokenService.java) follows the OAuth 2.0
Security Best Current Practice:

```mermaid
sequenceDiagram
    participant C as Client
    participant A as POST /auth/refresh
    participant S as RefreshTokenService
    participant DB as refresh_token table
    C->>A: {"refreshToken": R1}
    A->>S: rotate(R1)
    S->>DB: find by SHA-256(R1)
    alt unknown / expired / user disabled
        S-->>C: 401
    else R1 already used (revoked)
        S->>DB: revoke whole family (all tokens from that login)
        S->>DB: bump user's token_version (kills access tokens too)
        S-->>C: 401 "already used" – likely theft
    else valid
        S->>DB: revoke R1, store R2 (same family)
        A->>A: reload authorities from DB → new access token
        A-->>C: 200 {accessToken, refreshToken: R2, …}
    end
```

- Every refresh returns a **new** refresh token; the old one is dead.
- If an attacker and the real user both hold `R1`, whoever uses it **second** triggers reuse detection and both
  must log in again.
- Authorities are **re-read from the database** on refresh, so permission changes apply within one access-token
  lifetime at most.
- A nightly job (`@Scheduled`, 03:30) deletes expired refresh tokens.

### Logout and instant revocation

| Event | Refresh tokens | Access tokens |
|---|---|---|
| `POST /auth/logout` (this device) | this one revoked | expires naturally (≤ 15 min) |
| Password change (`PUT /account/password`) | all revoked | **invalid immediately** |
| Admin password reset | all revoked | **invalid immediately** |
| User disabled / student deleted | all revoked | **invalid immediately** |
| Refresh-token reuse detected | family revoked | **invalid immediately** |

"Invalid immediately" works through `token_version`: `TokenVersionService.invalidateAccessTokens(user)` increments
the column inside the same transaction and clears its cache **after commit**, so every older JWT fails the `ver`
check on the next request.

> With several app instances, other instances may trust their cached version for up to
> `app.jwt.token-version-cache-seconds` (default 10 s). Use a shared cache (e.g. Redis) for strict multi-instance
> revocation.

---

## Authorization

### Roles and permissions model

Permissions are seeded by Flyway (`V2__seed_roles_and_permissions.sql`); afterwards the **database is the source
of truth** – change `role_permission` / `user_permission` without redeploying.

| Permission | ADMIN | ADMINTRAINEE | STUDENT |
|---|:-:|:-:|:-:|
| `student:read` | ✅ | ✅ | ✅ |
| `student:write` | ✅ | | |
| `course:read` | ✅ | ✅ | ✅ |
| `course:write` | ✅ | | |
| `student_profile:read` | ✅ | ✅ | |
| `student_profile:read_own` | | | ✅ |
| `student_profile:create` | ✅ | | |
| `student_profile:update` | ✅ | ✅ | |
| `student_profile:update_own` | | | ✅ |
| `student_profile:delete` | ✅ | | |
| `user:manage` | ✅ | | |

A single user can also get extra permissions directly (`user_permission`) without a new role.

### Method security with `@Can…` annotations

`@EnableMethodSecurity` is on, and every endpoint carries a permission annotation. Permission names live in one
class, [`Permissions`](src/main/java/com/example/jpa/common/security/Permissions.java), and each annotation is a
meta-annotation over `@PreAuthorize`:

```java
@Target(ElementType.METHOD) @Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('" + Permissions.STUDENT_READ + "')")
public @interface CanReadStudents { }
```

```java
@CanReadStudents
@GetMapping("/students")
public List<StudentResponse> findAll() { … }
```

A typo in a permission name is a **compile error**, not a silent 403. Code checks *permissions*, never role
names, so changing what a role may do is a database change.

### Ownership rules

Some permissions only apply to the caller's **own** data (`…_own`). The annotation combines the permission with a
bean check through SpEL:

```java
@PreAuthorize("hasAuthority('student_profile:update') or "
            + "(hasAuthority('student_profile:update_own') and @profileSecurity.isProfileOwner(#id, authentication))")
public @interface CanUpdateStudentProfile { }
```

`ProfileSecurity.isProfileOwner` follows *resource → owner record → `user_id`* and compares it with
`authentication.getName()`. The method parameter is named for SpEL with `@P("id")`.

---

## Errors: where 401 and 403 come from

| Status | Produced by | When |
|---|---|---|
| **401** | `JwtUsernameAndPasswordAuthenticationFilter` | wrong username/password, disabled account, bad JSON on `/login` |
| **401** | `JwtTokenVerifier` (JSON body) | Bearer token expired, tampered, signed with another key, revoked (`ver`) |
| **401** | `AuthorizationFilter` → entry point | no credentials on a protected URL |
| **401** | `GlobalExceptionHandler` (`UnauthorizedException`) | invalid / expired / reused refresh token |
| **403** | method security → `AccessDeniedException` → `GlobalExceptionHandler` | logged in, but missing the permission or not the owner |
| **400** | `GlobalExceptionHandler` | Bean Validation failures (with per-field messages) |

Errors from the handler and the token verifier share one JSON shape:

```json
{ "timestamp": "…", "status": 403, "error": "Forbidden",
  "message": "You don't have permission to do this", "path": "/students" }
```

---

## Account lifecycle

| Concern | Implementation |
|---|---|
| First admin | `DataInitializer` creates one **only if no ADMIN exists**, from `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD` (or prints a random password once). Nothing hard-coded. |
| Staff users | `POST /users` (needs `user:manage`) – random temporary password returned once |
| Self-service | `PUT /account/password` – checks the current password, revokes all sessions |
| Admin resets | `POST /users/{id}/reset-password` – new temporary password, sessions revoked |
| Disable / enable | `PUT /users/{id}/disable` – can't disable yourself or the last active admin |
| Dev users | `DevDataInitializer` creates demo users **only** with the `dev` profile |

---

## Configuration and secrets

Nothing secret is committed. `application.properties` only has placeholders:

```properties
spring.datasource.password=${DB_PASSWORD:}
app.jwt.secret-key=${JWT_SECRET_KEY:}
app.jwt.token-prefix=Bearer
app.jwt.expiration-minutes=15
app.jwt.refresh-token-days=7
app.jwt.token-version-cache-seconds=10
app.bootstrap.admin.username=${APP_ADMIN_USERNAME:admin}
app.bootstrap.admin.password=${APP_ADMIN_PASSWORD:}
```

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `JWT_SECRET_KEY` | Base64 HMAC key, **≥ 32 bytes** – `openssl rand -base64 32`. `JwtKeyConfig` fails at startup if missing or too short |
| `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD` | first admin (only when no admin exists) |

For local development, put them in `src/main/resources/local.properties` (git-ignored):

```properties
spring.datasource.password=your-db-password
app.jwt.secret-key=<openssl rand -base64 32>
spring.profiles.active=dev
```

---

## Running it

Prerequisites: **JDK 25**, **PostgreSQL**. Flyway creates the schema on first start.

```bash
./mvnw spring-boot:run          # http://localhost:8080
```

```bash
# 1. Log in
curl -s -X POST localhost:8080/login -H 'Content-Type: application/json' \
     -d '{"username":"admin","password":"<admin password>"}'
# → {"accessToken":"eyJ…","refreshToken":"q8…","tokenType":"Bearer","expiresIn":900}

# 2. Call a protected endpoint
curl -s localhost:8080/students -H "Authorization: Bearer <accessToken>"

# 3. Get a new pair (the old refresh token stops working)
curl -s -X POST localhost:8080/auth/refresh -H 'Content-Type: application/json' \
     -d '{"refreshToken":"<refreshToken>"}'

# 4. Log out
curl -s -X POST localhost:8080/auth/logout -H 'Content-Type: application/json' \
     -d '{"refreshToken":"<refreshToken>"}'
```

---

## Testing the security

```bash
./mvnw test
```

| Test | What it proves |
|---|---|
| `JwtTokenVerifierTest` | valid token logs the user in with the right authorities; expired, wrong-key, tampered payload, revoked `ver`, disabled user → 401; Basic header passes through |
| `RefreshTokenServiceTest` | only the hash is stored; rotation; **reuse revokes the family and access tokens**; expired / unknown / disabled → 401 |
| `TokenVersionServiceTest` | caching; bump + cache cleared so revocation is seen at once |
| `*ControllerSecurityTest` (`@WebMvcTest` + real `SecurityConfig`) | 401 without credentials, 403 without the permission, 2xx with it, own-vs-others rules, Bearer tokens end-to-end, validation errors |
| `JpaSecurityUserDaoTest` | authorities = roles + role permissions + direct grants |
| `ApplicationTests` | the whole app starts: Flyway migrations + Hibernate schema validation |

**Postman:** `postman/Student-Registration-API.postman_collection.json` runs ~75 requests as admin, trainee and
student, including login, refresh, simulated token theft, logout and the instant cut-off of a disabled user.

---

## How to protect a new endpoint

1. **Permission** – add it in a new migration (never edit an old one):
   ```sql
   -- V5__add_report_permissions.sql
   INSERT INTO app_permission (name, description) VALUES ('report:read', 'Read reports');
   INSERT INTO role_permission (role_id, permission_id)
   SELECT r.id, p.id FROM app_role r, app_permission p WHERE r.name = 'ADMIN' AND p.name = 'report:read';
   ```
2. **Constant** – `public static final String REPORT_READ = "report:read";` in `Permissions`.
3. **Annotation** – `@CanReadReports` with `@PreAuthorize("hasAuthority('" + Permissions.REPORT_READ + "')")`.
4. **Use it** on the controller method.
5. **Test** – add a `@WebMvcTest` case for 401 / 403 / 200.

---

## Code map

```
src/main/java/com/example/jpa
├── auth/
│   ├── user/    SecurityUser (UserDetails), DatabaseUserDetailsService, SecurityUserDao, JpaSecurityUserDao
│   ├── login/   JwtUsernameAndPasswordAuthenticationFilter, UsernameAndPasswordAuthenticationRequest
│   ├── jwt/     JwtService (create), JwtTokenVerifier (verify), JwtKeyConfig, JwtProperties, TokenVersionService
│   └── token/   AuthController (/auth/refresh, /auth/logout), RefreshToken, RefreshTokenService, TokenResponse
├── common/
│   ├── exception/  GlobalExceptionHandler, ErrorResponse, NotFound/Conflict/BadRequest/Unauthorized exceptions
│   └── security/   Permissions, @Can… annotations, TemporaryPasswordGenerator
├── config/      SecurityConfig, PasswordConfig, SchedulingConfig, bootstrap/ (first admin, dev users)
├── user/        AppUser, Role, Permission · account/ (own password) · admin/ (staff management)
└── student/, studentprofile/ (+ ProfileSecurity), school/   ← sample resources being protected

src/main/resources/db/migration
V1 schema · V2 roles & permissions · V3 refresh tokens · V4 token_version
```

---

## Roadmap

- Rate limiting and account lockout on `/login` and `/auth/refresh`
- Force a password change after a temporary password; reject breached passwords (`CompromisedPasswordChecker`)
- Turn off HTTP Basic outside `dev`; HTTPS + HSTS
- JSON body for filter-level 401/403 (custom `AuthenticationEntryPoint` / `AccessDeniedHandler`)
- `iss` / `aud` / `jti` claims, key rotation with `kid`; evaluate Spring's OAuth2 Resource Server
- HttpOnly refresh-token cookie + CSRF for a browser front end; CORS
- Security audit log from authentication events
