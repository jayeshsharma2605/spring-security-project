# Spring Security Project — Student Registration API

A REST API for managing schools, students and student profiles, built to explore **production-style Spring Security**:
database-backed users, role- and permission-based access control, ownership rules, and JWT authentication with
short-lived access tokens, rotating refresh tokens and instant revocation.

---

## Tech stack

| | |
|---|---|
| Language / runtime | Java 25 |
| Framework | Spring Boot 4.2 (Spring Framework 7, Spring Security 7) |
| Persistence | Spring Data JPA / Hibernate 7, PostgreSQL |
| Schema migrations | Flyway (`ddl-auto=validate`) |
| Tokens | JJWT 0.13 (HS256) |
| Validation | Jakarta Bean Validation |
| Build | Maven (wrapper included) |
| Tests | JUnit 5, Mockito, Spring MVC Test (`@WebMvcTest`), Spring Security Test, Postman collection |

---

## Features

**Authentication**
- Users stored in PostgreSQL, passwords hashed with **BCrypt**, loaded through `DaoAuthenticationProvider`
- `POST /login` returns a **JWT access token (15 min)** and an **opaque refresh token (7 days)**
- **Refresh token rotation** – every refresh returns a new pair; the old refresh token stops working
- **Reuse detection** – presenting an already-used refresh token revokes the whole token family (likely theft)
- **Instant revocation** – a `token_version` on each user is embedded in every access token; password change,
  password reset, disabling a user or token theft bump it, so existing access tokens are rejected immediately
- Refresh tokens are stored only as **SHA-256 hashes**; expired ones are purged nightly
- Stateless (`SessionCreationPolicy.STATELESS`); HTTP Basic is still enabled for local testing

**Authorization**
- **Roles and permissions in the database** (`app_role`, `app_permission`, `role_permission`), plus per-user
  extra permissions (`user_permission`)
- Method security with readable annotations, e.g. `@CanReadStudents`, `@CanUpdateStudentProfile`
  (all permission names live in one class, `Permissions`)
- **Ownership rules** – a student can read and update **only their own** profile (`ProfileSecurity`)

**Account management**
- First admin is created from environment variables on first start (no hard-coded admin)
- Creating a student also creates their login (username = email, random temporary password, `STUDENT` role)
- Admin API for staff users (create, list, enable/disable, reset password) with safeguards
  (can't disable yourself or the last active admin)
- Users can change their own password

**Engineering**
- Consistent JSON error format for every error, with per-field validation messages
- Flyway migrations, Hibernate schema validation
- Secrets (DB password, JWT key) come from environment variables or a git-ignored `local.properties`
- `dev` profile for SQL logging and demo users

---

## Roles and permissions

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

Defaults are seeded by `V2__seed_roles_and_permissions.sql`; after that the database is the source of truth
(change `role_permission` / `user_permission` without redeploying).

---

## API

### Authentication

| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/login` | `{ "username", "password" }` | Returns `{ accessToken, refreshToken, tokenType, expiresIn }` |
| POST | `/auth/refresh` | `{ "refreshToken" }` | New token pair; old refresh token is revoked |
| POST | `/auth/logout` | `{ "refreshToken" }` | Revokes the refresh token (204) |
| PUT | `/account/password` | `{ "currentPassword", "newPassword" }` | Any logged-in user; logs out all devices |

Send the access token as `Authorization: Bearer <accessToken>`.

### Resources

| Method | Path | Required permission |
|---|---|---|
| GET | `/students`, `/students/{id}`, `/students/search/{name}` | `student:read` |
| POST | `/students` | `student:write` (also creates the student's login) |
| DELETE | `/students/{id}` | `student:write` (disables the login) |
| POST | `/students/{id}/reset-password` | `student:write` |
| GET | `/schools` | `course:read` |
| POST | `/schools` | `course:write` |
| GET | `/student-profiles` | `student_profile:read` |
| GET | `/student-profiles/{id}`, `/students/{id}/profile` | `student_profile:read`, or `read_own` for your own |
| POST | `/student-profiles` | `student_profile:create` |
| PUT | `/student-profiles/{id}` | `student_profile:update`, or `update_own` for your own |
| DELETE | `/student-profiles/{id}` | `student_profile:delete` |
| POST / GET | `/users` | `user:manage` |
| POST | `/users/{id}/reset-password` | `user:manage` |
| PUT | `/users/{id}/disable`, `/users/{id}/enable` | `user:manage` |

### Error format

```json
{
  "timestamp": "2026-12-27T18:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/students",
  "fieldErrors": { "email": "email must be a valid email address" }
}
```

`401` = not logged in / invalid, expired or revoked token · `403` = logged in but missing the permission.

---

## Getting started

### Prerequisites
- JDK 25
- PostgreSQL (any recent version)

### 1. Database
Create a database (or use the default `postgres` one). Flyway creates all tables on first start.

### 2. Configuration
Secrets are **never** committed. Either set environment variables:

| Variable | Purpose |
|---|---|
| `DB_URL` | JDBC URL (default `jdbc:postgresql://localhost:5432/postgres`) |
| `DB_USERNAME` | default `postgres` |
| `DB_PASSWORD` | database password |
| `JWT_SECRET_KEY` | Base64 key, at least 32 bytes — generate with `openssl rand -base64 32` |
| `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD` | first admin, created only if no admin exists |

…or, for local development, create `src/main/resources/local.properties` (git-ignored):

```properties
spring.datasource.password=your-db-password
app.jwt.secret-key=<output of: openssl rand -base64 32>
spring.profiles.active=dev
```

If `APP_ADMIN_PASSWORD` is not set, a random admin password is generated and printed **once** in the log.
The `dev` profile also creates demo users `student / student123` and `trainee / trainee123`.

### 3. Run
```bash
./mvnw spring-boot:run
```
The API listens on `http://localhost:8080`.

### 4. Try it
```bash
# Log in
curl -s -X POST localhost:8080/login -H 'Content-Type: application/json' \
     -d '{"username":"admin","password":"<admin password>"}'

# Use the access token
curl -s localhost:8080/students -H "Authorization: Bearer <accessToken>"

# Refresh
curl -s -X POST localhost:8080/auth/refresh -H 'Content-Type: application/json' \
     -d '{"refreshToken":"<refreshToken>"}'
```

---

## Testing

```bash
./mvnw test
```
- **Unit tests** for services and security components (Mockito)
- **Security slice tests** (`@WebMvcTest` + the real `SecurityConfig`): 401 / 403 / 200, validation, Bearer tokens
- `ApplicationTests` starts the full application against the configured database (runs Flyway + schema validation)

**Postman:** import `postman/Student-Registration-API.postman_collection.json` and run the whole collection
(Runner). It covers every endpoint as admin, trainee and student, plus login, refresh, token-theft detection,
logout and instant revocation. Update `admin_password` in the collection variables if yours differs.

---

## Project structure

```
src/main/java/com/example/jpa
├── auth/
│   ├── user/        SecurityUser, DatabaseUserDetailsService, SecurityUserDao, JpaSecurityUserDao
│   ├── login/       JwtUsernameAndPasswordAuthenticationFilter (POST /login)
│   ├── jwt/         JwtService, JwtTokenVerifier, JwtProperties, JwtKeyConfig, TokenVersionService
│   └── token/       AuthController (/auth/refresh, /auth/logout), RefreshToken + service + repository
├── common/
│   ├── exception/   GlobalExceptionHandler, ErrorResponse, NotFound/Conflict/BadRequest/Unauthorized
│   └── security/    Permissions, @Can… annotations, TemporaryPasswordGenerator
├── config/          SecurityConfig, PasswordConfig, SchedulingConfig
│   └── bootstrap/   DataInitializer (first admin), DevDataInitializer (dev demo users)
├── user/            AppUser, Role, Permission (+ repositories)
│   ├── account/     change own password
│   └── admin/       staff user management
├── student/         students (+ their login)
├── studentprofile/  profiles + ProfileSecurity (ownership)
└── school/          schools

src/main/resources
├── application.properties, application-dev.properties
└── db/migration/    V1 schema · V2 roles & permissions · V3 refresh tokens · V4 token version
```

---

## Roadmap

- Rate limiting and account lockout on `/login` and `/auth/refresh`
- Force password change after a temporary password; check new passwords against breached-password lists
- Disable HTTP Basic outside `dev`; enforce HTTPS / HSTS
- JSON body for filter-level 401/403 (custom `AuthenticationEntryPoint` / `AccessDeniedHandler`)
- `iss` / `aud` / `jti` claims and key rotation (`kid`); consider Spring's OAuth2 Resource Server
- HttpOnly cookie for the refresh token when a browser front end is added; CORS configuration
- Rename `course:*` permissions to `school:*`
