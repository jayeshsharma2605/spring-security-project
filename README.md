# Spring Security Project

A stateless REST API secured as an **OAuth2 resource server** with **Spring Security 7 on Spring Boot 4**:
single sign-on through a separate identity provider, permission-based authorization, ownership rules and token
revocation.

It is one of three applications that work together:

| Repository | Role |
|---|---|
| [auth-server](https://github.com/jayeshsharma2605/auth-server) | OpenID Connect identity provider: logs users in and issues tokens |
| **spring-security-project** (this one) | The `student-api` resource server: checks tokens and enforces permissions |
| [demo-client](https://github.com/jayeshsharma2605/demo-client) | Web app that logs in at auth-server and calls this API |

> The school/student/profile endpoints only exist to have something to protect. This README is about how the
> security works.

## Tech stack

| | |
|---|---|
| Runtime | Java 25 |
| Framework | Spring Boot 4.2, Spring Security 7 (OAuth2 Resource Server) |
| Persistence | Spring Data JPA, PostgreSQL, Flyway migrations (`ddl-auto=validate`) |
| Tests | JUnit 5, Mockito, `@WebMvcTest` with Spring Security Test |

## How a request is secured

```mermaid
sequenceDiagram
    participant C as Client
    participant A as auth-server
    participant S as student-api
    C->>A: log in (authorization code + PKCE)
    A-->>C: access token (JWT, aud = student-api)
    C->>S: GET /students, Authorization: Bearer token
    S->>A: fetch public keys (JWKS, cached)
    S->>S: check signature, exp, iss, aud
    S->>A: is it still active? (introspection, cached 30 s)
    S->>S: check permission and ownership
    S-->>C: 200, 401 or 403
```

| Decision | Why |
|---|---|
| This API never sees passwords | Login, sessions, MFA and token refresh all live in auth-server |
| Audience check (`aud` = `student-api`) | A token issued for another application is refused here |
| Introspection on top of JWT validation | A JWT stays valid until it expires; asking auth-server lets a revoked token stop working within 30 seconds |
| Fail closed | If auth-server can't be reached to check a token, the token is rejected |
| Permissions, not roles, in code | Code asks "may this user do X?"; roles are bundles of permissions held at auth-server |
| Stateless, CSRF disabled | Tokens travel in the `Authorization` header, never in cookies |

The token checks are in [`AuthServerTokenConfig`](src/main/java/com/example/jpa/auth/server/AuthServerTokenConfig.java)
and [`ActiveTokenValidator`](src/main/java/com/example/jpa/auth/server/ActiveTokenValidator.java); the filter chain is in
[`SecurityConfig`](src/main/java/com/example/jpa/config/SecurityConfig.java).

## Authorization

The token's `authorities` claim carries the user's roles and permissions for this API.

| Permission | ADMIN | ADMINTRAINEE | STUDENT |
|---|:-:|:-:|:-:|
| `student:read` | ✅ | ✅ | ✅ |
| `student:write` | ✅ | | |
| `course:read` (schools) | ✅ | ✅ | ✅ |
| `course:write` (schools) | ✅ | | |
| `student_profile:read` | ✅ | ✅ | |
| `student_profile:read_own` | | | ✅ |
| `student_profile:create` | ✅ | | |
| `student_profile:update` | ✅ | ✅ | |
| `student_profile:update_own` | | | ✅ |
| `student_profile:delete` | ✅ | | |
| `user:manage` | ✅ | | |

**Method security.** Each permission has its own annotation, built on `@PreAuthorize`. Permission names live in one
class, so a typo is a compile error instead of a silent 403.

```java
@CanReadStudents
@GetMapping
public List<StudentResponse> findAll() { ... }
```

**Ownership rules.** The `_own` permissions only apply to the caller's own data:

```java
@PreAuthorize("hasAuthority('student_profile:update') or "
            + "(hasAuthority('student_profile:update_own') and @profileSecurity.isProfileOwner(#id, authentication))")
```

`ProfileSecurity` compares the profile's linked username with the token's `sub`. An unknown profile also returns 403,
so the API doesn't reveal which ids exist.

## Managing logins

Creating a student or a staff user here also creates their login at auth-server, through its admin API. This API calls
it as itself, with a `client_credentials` service token (see
[`AuthServerUsers`](src/main/java/com/example/jpa/auth/server/AuthServerUsers.java)). Password resets and
enable/disable work the same way. An admin can't disable their own account or the last active admin.

## Endpoints

| Method and path | Needs |
|---|---|
| `GET /students`, `GET /students/{id}`, `GET /students/search/{name}` | `student:read` |
| `POST /students`, `DELETE /students/{id}`, `POST /students/{id}/reset-password` | `student:write` |
| `GET /schools` · `POST /schools` | `course:read` · `course:write` |
| `GET /student-profiles` | `student_profile:read` |
| `GET /student-profiles/{id}`, `GET /students/{id}/profile` | `student_profile:read`, or `read_own` for your own |
| `PUT /student-profiles/{id}` | `student_profile:update`, or `update_own` for your own |
| `POST /student-profiles` · `DELETE /student-profiles/{id}` | `student_profile:create` · `student_profile:delete` |
| `/users` (create, list, reset password, enable, disable) | `user:manage` |

Application errors share one JSON shape: timestamp, status, error, message, path and, for validation, the field errors.

## Running it

You need JDK 25, PostgreSQL and a running [auth-server](https://github.com/jayeshsharma2605/auth-server) with its `dev`
profile, which registers this API and the demo users.

1. Create `src/main/resources/local.properties` (git-ignored):

   ```properties
   spring.profiles.active=dev
   spring.datasource.password=...
   # the same value as app.dev.student-api-secret in auth-server
   AUTH_SERVER_INTROSPECTION_SECRET=...
   ```

2. Start it. Flyway creates the schema on the first start.

   ```bash
   ./mvnw spring-boot:run      # http://localhost:8080
   ```

3. The easiest way to try it is [demo-client](https://github.com/jayeshsharma2605/demo-client): log in as `student1` and
   open `/students`.

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `AUTH_SERVER_ISSUER` | Address of auth-server (default `http://auth-server:9000`) |
| `AUTH_SERVER_AUDIENCE` | Audience a token must have (default `student-api`) |
| `AUTH_SERVER_INTROSPECTION_SECRET` | This API's client secret at auth-server |

## Tests

`./mvnw test` (the application start-up test needs PostgreSQL).

| Test | What it covers |
|---|---|
| `ActiveTokenValidatorTest` | Active and revoked tokens, caching, and refusal when auth-server is unreachable |
| `*ControllerSecurityTest` | 401 without a token, 403 without the permission, own-vs-others rules, validation errors |
| `ProfileSecurityTest` | Ownership checks |
| `*ServiceTest` | Business rules, including the last-admin and own-account protections |

The Postman collection in `postman/` was written before the move to single sign-on, so its login requests no longer apply.

## History

The first version issued its own JWTs, with rotating refresh tokens. Logins then moved to auth-server, so this API now
only verifies tokens. The earlier implementation is in the commit history.
