# Store — backend

Backend of a multi-organization store, built with Spring Boot (the browser apps are in [`../frontend`](../frontend), see the [project README](../README.md)). This first part covers **who can use the system and what they can do**: users, organizations, login with stateless JWT tokens, and role-based permissions.

- [Tech stack](#tech-stack)
- [Running locally](#running-locally)
- [Concepts](#concepts): organizations, users and roles
- [Permissions](#permissions)
- [Authentication (JWT)](#authentication-jwt)
- [API reference](#api-reference)
- [Errors](#errors)
- [Database](#database)
- [Project structure](#project-structure)
- [Tests](#tests)
- [Known limitations](#known-limitations)

---

## Tech stack

| | |
|---|---|
| Language / framework | Java 17, Spring Boot 4.1 (Web MVC, Data JPA, Validation) |
| Security | Spring Security 7 + OAuth2 Resource Server (JWT, HS256, Nimbus) |
| Database | PostgreSQL 17; schema managed by Flyway; Hibernate only validates it |
| Local infra | Docker Compose (`compose.yaml`), started automatically by `spring-boot-docker-compose` |
| Tests | JUnit 5, MockMvc, Testcontainers (throwaway Postgres) |
| CI | GitHub Actions: build, then test, on PRs into `main` and pushes to `main`; a `v*` tag on `main` also deploys (see the root README) |

## Running locally

Prerequisites: JDK 17 and Docker Desktop running. All commands below run from this `backend/` folder (in IntelliJ: run configuration **Backend (local)**).

1. Create `src/main/resources/application-local.properties`. This file is **git-ignored and must never be committed**:

   ```properties
   # >= 32 characters, e.g. the output of: openssl rand -base64 48
   store.jwt.secret=<random secret>

   # The SUPER_ADMIN's username, checked at every startup (see "Bootstrap")
   store.super-admin.username=super.admin

   # Only used to create the SUPER_ADMIN on first start
   store.super-admin.password=<your password>
   store.super-admin.name=<name>
   store.super-admin.surname=<surname>

   # Password of all the sample users created by the dev seeder
   store.dev-seed.password=store-dev-password

   # Browser front-ends allowed to call the API from another origin (CORS)
   store.security.cors-allowed-origins=http://localhost:5173,http://localhost:5174
   ```

2. Start the app with the `local` profile:

   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local      # Windows: mvnw.cmd ...
   ```

   This starts the Postgres container, runs the Flyway migrations, creates the SUPER_ADMIN, seeds the sample data and listens on `http://localhost:8080`.

3. Log in and call the API:

   ```bash
   TOKEN=$(curl -s -X POST localhost:8080/auth/login -H 'Content-Type: application/json' \
     -d '{"username":"olivia.bennett","password":"store-dev-password"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
   curl -s localhost:8080/users/me -H "Authorization: Bearer $TOKEN"
   ```

Useful commands:

- `docker compose down -v` wipes the database. The next start recreates and reseeds everything.
- `./mvnw test` runs the tests. Docker must be running.

### Configuration

| Property | Env var | Default | Notes |
|---|---|---|---|
| `store.jwt.secret` | `STORE_JWT_SECRET` | none | **Required**, at least 32 characters. Changing it invalidates every token. |
| `store.jwt.ttl` | | `1h` | Token lifetime |
| `store.jwt.issuer` | | `store` | `iss` claim, checked on every request |
| `store.super-admin.username` | `STORE_SUPER_ADMIN_USERNAME` | none | **Required.** The one SUPER_ADMIN; not in the repository, so a deployment's admin login isn't public knowledge |
| `store.super-admin.password` / `.name` / `.surname` | `STORE_SUPER_ADMIN_PASSWORD` / `_NAME` / `_SURNAME` | none | Required only while the SUPER_ADMIN doesn't exist yet |
| `store.dev-seed.password` | | none | `local` profile only |
| `store.security.cors-allowed-origins` | `STORE_CORS_ALLOWED_ORIGINS` | empty | Comma-separated browser origins allowed to call the API (see [CORS](#cors)) |
| `store.security.require-https` | `STORE_REQUIRE_HTTPS` | `false` | **Set to `true` in every real deployment** (see [HTTPS](#https)) |
| `server.port` | `PORT` | `8080` | Set by hosting platforms such as Render |
| `store.security.client-ip-header` | `STORE_CLIENT_IP_HEADER` | empty (connection address) | Header with the visitor's IP for the login rate limit, set by a trusted proxy that overwrites it: `CF-Connecting-IP` behind Cloudflare (Render), `Fly-Client-IP` on Fly.io, `X-Real-IP` behind your own nginx. Empty when nothing sits in front |
| `spring.datasource.url` / `.username` / `.password` | `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | from `compose.yaml` locally | Required in a deployment |

The app **refuses to start** if the JWT secret is missing or too short, if the SUPER_ADMIN username is missing, or if the SUPER_ADMIN has to be created but its password, name or surname is missing.

In the hosted environment these are Render env vars (declared in `render.yaml`): see [Deployment](../README.md#deployment) in the root README.

`application-local.properties` and `sample-curls.txt` never end up in a jar (excluded by `maven-jar-plugin`) or in the Docker image (`.dockerignore`), even when built on a machine that has them.

## Concepts

### Organizations

An organization is a group of users, for example a shop or a company using the store. It has an `id` (UUID) and a unique `name`.

- Only the SUPER_ADMIN creates and renames organizations.
- **Organizations can't be deleted through the API.** They are removed only manually in the database, together with everything that references them (see [Purging an organization](#purging-an-organization-manual-only)).
- A new organization starts empty. The SUPER_ADMIN then gives it its first ADMIN.
- Once it has an ADMIN, an organization **always keeps at least one**. Deleting the last ADMIN is refused (409): add another ADMIN first.
- An organization may contain only ADMINs. There is no minimum number of REGULARs.

### Users and roles

Every user has `name`, `surname`, a unique `username`, a BCrypt-hashed password and exactly one role.

**Usernames are case-insensitive.** They are stored trimmed and lower-cased (`" Olivia.Bennett "` becomes `olivia.bennett`), and every lookup, login included, is normalized the same way. So `Olivia.Bennett` and `olivia.bennett` are the same username: a second one is refused with 409. The database backs this up with a unique index on `lower(username)`. Passwords stay case-sensitive.

Roles:

| Role | Organization | Who creates it | Purpose |
|---|---|---|---|
| `SUPER_ADMIN` | none (above all organizations) | the application, at startup | Owner of the store: manages organizations and their users |
| `ADMIN` | exactly one | the SUPER_ADMIN | Manages the REGULAR users of their organization |
| `REGULAR` | exactly one | an ADMIN of the same organization | Uses the store |

Invariants enforced by the **database**, not only by code:

- There is at most one SUPER_ADMIN (partial unique index).
- The SUPER_ADMIN has no organization, and every other user has one (CHECK constraint).
- `role` is one of the three values (CHECK constraint).
- An organization with users or sales can't be deleted with a plain `DELETE` (foreign keys `ON DELETE RESTRICT`): only by the [manual purge](#purging-an-organization-manual-only).

Rules enforced by the application:

- A user's **role and organization never change** after creation. There is no endpoint for that, and sending those fields gets a 400.
- **Nobody modifies another user.** Everyone edits only their own profile through `/users/me`.
- The SUPER_ADMIN's username can't be changed.

### Bootstrap: the SUPER_ADMIN

`SuperAdminInitializer` runs at every startup:

| Situation | What happens |
|---|---|
| No username configured | Startup fails |
| No SUPER_ADMIN in the DB | Creates it with the configured username (`super.admin` locally and in tests), password, name and surname. Fails startup if any of them is missing. |
| The configured user exists as SUPER_ADMIN | Nothing. A password changed later through the API is **not** overwritten. |
| The SUPER_ADMIN has a different username, or the configured username belongs to a normal user | Startup fails with an explanation |

### Sample data (local profile only)

With the `local` profile, `DevDataSeeder` fills an **empty** database (no organizations). It never runs in tests, CI or production.

- It creates `organization_1` … `organization_5`, each with 1 ADMIN and 3 REGULARs.
- Usernames are `firstname.lastname`, and every sample user has the password `store.dev-seed.password`.

| Organization | ADMIN | REGULARs |
|---|---|---|
| organization_1 | olivia.bennett | james.carter, emily.hughes, daniel.foster |
| organization_2 | william.hayes | sophie.turner, henry.walsh, grace.mitchell |
| organization_3 | charlotte.reed | thomas.barker, lucy.palmer, jack.spencer |
| organization_4 | george.ellis | amelia.clarke, oliver.grant, hannah.price |
| organization_5 | isabella.morgan | samuel.brooks, chloe.ward, benjamin.shaw |

`DevArticleSeeder` (same profile) fills an **empty** catalog with 200 sample **common** articles (no organization, seen by all, unlimited stock): 20 products × 10 colors, codes `ART-0001` … `ART-0200` (e.g. `ART-0001` = "Ballpoint pen, black", 1.20). Outside local development they come from `deploy/articles.sql`. No sample sales are created.

## Permissions

| Endpoint | SUPER_ADMIN | ADMIN | REGULAR |
|---|---|---|---|
| `POST /auth/login` | ✅ | ✅ | ✅ |
| `GET /users/me` | ✅ | ✅ | ✅ |
| `PATCH /users/me` | name, surname, password | name, surname, username, password | same as ADMIN |
| `POST /users` | creates an **ADMIN** in the `organizationId` given | creates a **REGULAR** in **own** organization | 403 |
| `GET /users` | everybody (optional `?organizationId=`) | REGULARs of own organization | 403 |
| `GET /users/{id}` | anybody | REGULARs of own organization | 403 |
| `DELETE /users/{id}` | anybody except self and the last ADMIN of an organization | REGULARs of own organization | 403 |
| `POST /users/{id}/password-reset` | anybody except self | REGULARs of own organization | 403 |
| `POST /auth/password-reset` | no login needed: the link's token is the credential | | |
| `/organizations/**` (all methods) | ✅ | 403 | 403 |

Permissions are checked in two layers:

1. **By role** (`SecurityConfig`): can this role call this endpoint at all? If not, the answer is **403**.
2. **By target** (`UserAccessPolicy` + `UserService`): can this caller act on *this* user? If not, the answer is **404, not 403**. To an ADMIN, a user of another organization looks exactly like a user that doesn't exist, so ids can't be probed across organizations.

## Authentication (JWT)

Authentication is **stateless**: there is no server-side session. After logging in, the client sends a signed token with every request.

```
Client                                   Server
  |  POST /auth/login {username,password}  |
  |--------------------------------------->|  look up user, check password (BCrypt)
  |  200 {accessToken, "Bearer", 3600}     |  sign a JWT (HS256, 1h)
  |<---------------------------------------|
  |                                        |
  |  GET /users/me                         |
  |  Authorization: Bearer <accessToken>   |  1. check signature, expiry, issuer
  |--------------------------------------->|  2. reload user from DB (exists? version matches?)
  |  200 {...}                             |  3. role + organization taken from the DB
  |<---------------------------------------|
```

### Login

`POST /auth/login` with `{"username": "...", "password": "..."}`:

- **200** `{"accessToken": "<jwt>", "tokenType": "Bearer", "expiresIn": 3600}`
- **401** `Invalid username or password`. The answer is identical for an unknown username and a wrong password. An unknown username also runs a dummy BCrypt check, so response times don't reveal which usernames exist.
- **429** `Too many failed login attempts: try again in N minute(s)`, with a `Retry-After` header in seconds. This is the rate limit (`LoginRateLimiter`), checked before the password:

  | Counted | Limit | Effect |
  |---|---|---|
  | Failures for the same username (normalized) from the same IP | 5 in 15 minutes | That pair is locked until 15 minutes after its first failure |
  | Failures from the same IP, any username | 30 in 15 minutes | The IP is locked for every username |

  - **Why per (IP, username), not per username:** an attacker elsewhere can't lock a real user out of their own account.
  - **Clearing:** a successful login clears its pair.
  - **Storage:** counters live in memory, which works for the single backend instance. They reset on restart.
  - **The client IP** comes from the header named in `STORE_CLIENT_IP_HEADER`, when it's set and the request has it; otherwise from the connection. On Render that header is `CF-Connecting-IP`, which Cloudflare sets and overwrites with the visitor's IP. The connection address there is a Cloudflare edge server, a different one from request to request, which made the limit never trigger before `v0.5.0`. `X-Forwarded-For` is never used, because its first entries can be written by the client. **Only set the header when a proxy that overwrites it sits in front of the app**; otherwise clients could send it themselves, picking their IP to dodge the limit or to lock someone else out. IPs are never logged.

### The token

A JWT signed with HMAC-SHA256, using the server's secret:

```json
{
  "iss": "store",
  "sub": "8f2c…-user-id",
  "ver": 0,
  "iat": 1792080000,
  "exp": 1792083600
}
```

- `sub` is the user **id**, which never changes. Usernames can change.
- `ver` is the user's `token_version` at login time.
- **Nothing else**, on purpose: no role, organization or username.
  - The server takes them from the database on every request (see below), so a claim could only tempt someone to trust it someday. With a leaked signing secret, that would let a forged token claim any role.
  - A JWT is signed, not encrypted: anyone holding a token can read its payload. Keeping profile data out of it keeps it private.
  - Clients read the role and profile from `GET /users/me`; the apps do this right after login.

### What happens on every request

1. Spring Security checks the signature, accepting only HS256 with the server key. It then checks `exp` (required, no clock tolerance) and `iss`. Any failure gives a **401**.
2. `UserJwtAuthenticationConverter` loads the user by `sub` from the database:
   - If the user no longer exists, the answer is **401**. Deleting a user, or their organization, therefore **cuts them off immediately**, not when the token expires.
   - If `ver` ≠ the user's current `token_version`, the answer is **401**: the token was revoked.
   - The request's identity (role, organization) comes from the **database row**, so a stale claim can never grant access.

   The price is one primary-key lookup per request.

### Logout and revocation

- **Password change = logout everywhere.** `PATCH /users/me` with a new password increments `token_version`. Every token of that user, including the one used for the request, stops working, and the user must log in again.
- Changing name, surname or username does **not** invalidate tokens.
- There is no logout endpoint. A client logs out by discarding its token, which otherwise expires after 1 hour.
- There are no refresh tokens: when the token expires, the client logs in again.

### Passwords

Passwords are hashed with BCrypt through Spring's delegating encoder, stored as `{bcrypt}$2a$...`, so the algorithm can be upgraded later. They are never returned by the API.

Password policy, applied to every **new** password (user creation, `PATCH /users/me`, SUPER_ADMIN bootstrap, sample data):

- at least **8 characters**;
- at most **72 bytes** in UTF-8, which is BCrypt's limit.

Violations get a 400 (`errors.password`). Login doesn't apply the policy: a too-long password there is simply a 401. Passwords set before the policy existed keep working until they are changed.

### Forgotten passwords

Users have no email address, so a reset goes through the user's manager, with a **one-time link** (`PasswordResetService`, table `identity.password_reset_link`, V7):

1. **Creating the link:** whoever may delete the user calls `POST /users/{id}/password-reset`. That's the SUPER_ADMIN for anyone but themselves, or an ADMIN for the REGULARs of their organization. The apps show it as a "Create password reset link" button on the user page.
2. **The response** holds the link's secret: 256 random bits, **shown only this once**. The apps build `<store client>/#/reset-password/<token>`. The secret sits after `#`, so browsers never send it to any server.
3. **Handing it over:** the manager gives the link to the user privately. The manager never knows the new password.
4. **Using it:** the user opens the link and sets a new password with `POST /auth/password-reset {token, password}`, no login needed. The usual policy applies. Success revokes every session of the user (token version) and uses up the link.

Rules:
- **Valid 3 hours, one use.**
- **Only one live link per user:** a new link replaces the previous one, and any password change (reset or `PATCH /users/me`) cancels it.
- **Same answer for every bad link:** unknown, expired and used links all get 400 `errors.token`. A password the policy refuses (400 `errors.password`) leaves the link usable.
- **Only the SHA-256 of the secret is stored**, so the table can't be used to reset anyone. The logs never contain the secret.
- **Deleting a user** deletes their link (FK `ON DELETE CASCADE`). The organization purge reaches the links through the users.

**The SUPER_ADMIN** has nobody above them to create a link. If they forget their password:
1. Set a new `STORE_SUPER_ADMIN_PASSWORD` (plus `_NAME`/`_SURNAME`) in Render.
2. Delete the account in the database: `DELETE FROM identity.users WHERE role = 'SUPER_ADMIN';`. Nothing references the SUPER_ADMIN by foreign key.
3. Redeploy or restart. `SuperAdminInitializer` recreates the account with the configured username and the new password.

### HTTPS

A token is a bearer credential: anyone who sees it can use it until it expires. Real deployments must serve the API over HTTPS only:

- **`store.security.require-https=true`** redirects any plain-HTTP request to HTTPS. It is off by default only so that local development works on `http://localhost`.
- **Behind a TLS-terminating proxy or load balancer**, `server.forward-headers-strategy=native` makes Tomcat trust the proxy's `X-Forwarded-Proto`/`X-Forwarded-For`. It only accepts them from internal/private addresses, so the app knows the original request was HTTPS.
- HTTPS responses carry `Strict-Transport-Security` (HSTS), which tells browsers to never use plain HTTP for this host again.

### CORS

A browser front-end served from another origin (e.g. `https://shop.example.com` calling `https://api.example.com`) is only allowed to call the API if its origin is listed in `store.security.cors-allowed-origins`. The default list is empty, so no cross-origin browser access is allowed.

- **Allowed:** methods `GET`, `POST`, `PATCH`, `DELETE`; request headers `Authorization` and `Content-Type`.
- **Exposed to the browser:** `Location` and `WWW-Authenticate`.
- **Preflight** (`OPTIONS`) requests are answered without a token and cached for 1 hour.
- **No credentials mode:** the token travels in the `Authorization` header, never in cookies.
- **Requests from any other origin** get a 403.
- **Local profile:** allows `http://localhost:5173` (client) and `http://localhost:5174` (master console), the two apps in `../frontend`.

## API reference

All request and response bodies are JSON. Every endpoint except login requires `Authorization: Bearer <token>`.

The full contract (every endpoint, its body, responses and errors) is written as OpenAPI 3.1 in [`../api/`](../api): one file per area (`auth.yml`, `users.yml`, `organizations.yml`, `articles.yml`, `sales.yml`) plus `common.yml` (bearer auth, error format). The Java request/response types are in the package `com.example.store.api`. Keep the specs in sync when an endpoint changes. The tables below are a summary.

**Request bodies are strict.** An unknown field (for example `role`) gets a 400 instead of being silently ignored.

### Auth

| Method & path | Body | Success |
|---|---|---|
| `POST /auth/login` | `{username, password}` | 200 `TokenResponse` (429 when rate-limited) |
| `POST /auth/password-reset` | `{token, password}` | 204 |

### Users

`UserResponse`:

```json
{ "id": "…", "name": "Olivia", "surname": "Bennett", "username": "olivia.bennett",
  "role": "ADMIN", "organization": { "id": "…", "name": "organization_1" } }
```

`organization` is `null` for the SUPER_ADMIN.

| Method & path | Body | Success | Notable errors |
|---|---|---|---|
| `GET /users/me` | | 200 `UserResponse` | |
| `PATCH /users/me` | any of `{name, surname, username, password}` | 200 `UserResponse` | 400 null/blank/unknown field · 403 SUPER_ADMIN username · 409 username taken |
| `POST /users` | `{name, surname, username, password, organizationId?}` | 201 `UserResponse` + `Location` | 400 missing/blank field or wrong `organizationId` usage · 404 organization · 409 username taken |
| `GET /users[?organizationId=]` | | 200 `UserResponse[]`, sorted by username | |
| `GET /users/{id}` | | 200 `UserResponse` | 404 not found or not visible · 400 malformed UUID |
| `DELETE /users/{id}` | | 204 | 403 self · 404 not found or not visible · 409 last ADMIN |
| `POST /users/{id}/password-reset` | | 200 `{token, expiresAt}` (see [Forgotten passwords](#forgotten-passwords)) | 403 self or REGULAR · 404 not found or not visible |

`PATCH` is a partial update. Fields left out stay unchanged. An explicit `null` or a blank value gets a 400.

### Organizations (SUPER_ADMIN only)

`OrganizationResponse` is `{ "id": "…", "name": "organization_1" }`.

| Method & path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /organizations` | `{name}` | 201 + `Location` | 400 blank or longer than 100 · 409 name taken |
| `GET /organizations` | | 200, sorted by name | |
| `GET /organizations/{id}` | | 200 | 404 |
| `PATCH /organizations/{id}` | `{name}` | 200 (rename) | 404 · 409 name taken |

There is no `DELETE /organizations/{id}` (405): see [Purging an organization](#purging-an-organization-manual-only).

### Sales

Every sale belongs to an organization (`organizationId`); its lines belong to it through the sale. A sale may use the common articles and its organization's own (see [Articles](#articles)).

- ADMIN and REGULAR create sales for their own organization and see all of its sales. A sale of another organization is 404.
- SUPER_ADMIN sees the sales of any organization but can't create one (403): it has no organization.
- **The application never deletes sales or lines**: there is no endpoint (`DELETE /sales/{id}` is 405) and no delete in the code. They can be removed by hand in the database (see [Purging an organization](#purging-an-organization-manual-only)). A line can't be changed once created either (`Line.setQuantity` is private).

`SaleResponse` is the sale with its lines, ordered by `position`, loaded in a single query:

```json
{ "id": "…", "organizationId": "…", "createdBy": "Rita Regular", "createdAt": "2026-10-19T10:15:30",
  "total": 7.50, "lineCount": 1,
  "lines": [ { "id": "…", "position": 1, "articleId": "…", "articleCode": "PEN", "articleDescription": "Blue pen",
               "articleCurrentPrice": 2.75, "quantity": 3, "priceAtSaleTime": 2.50, "total": 7.50 } ] }
```

- `priceAtSaleTime` is the article price at the time of the sale; later price changes of the article don't affect it. `articleCurrentPrice` is the article's price today. Line `total` = `priceAtSaleTime` × `quantity`.
- The header's `total` (sum of the line totals) and `lineCount` are stored on the sale (V6) when it is created.
- `createdBy` is the seller's "name surname" **as a plain text snapshot**: no link to the user. Renaming or deleting the user doesn't change it. Sales created before V6 say `unknown`.

#### Creating a sale

`POST /sales` closes a sale. The client sends only articles and quantities:

```json
{ "lines": [ { "articleId": "…", "quantity": 20 }, { "articleId": "…", "quantity": 3 } ] }
```

The server sets everything else:

- the organization and `createdBy` come from the caller (loaded from the database on every request, never from the token's claims);
- `createdAt` is now;
- each line gets the article's current price and a `position` (1, 2, … in the given order);
- the header gets `total` and `lineCount`.

Validation (400, `errors` keyed by path):

- at least one line (`lines`), and no `null` line (`lines[i]`);
- `articleId` must be set and name a common article or one of the caller's organization (`lines[i].articleId`);
- the article must have enough stock left (`lines[i].quantity` = `only <n> left in stock for this line`): sold pieces leave the stock, see [Stock and sales](#articles);
- `quantity` must be a whole number from 1 to 20 (`lines[i].quantity`);
- unknown fields such as `total` or `price` are rejected.

The same article may appear on several lines: the client splits quantities above 20. The answer is 201 with `Location: /sales/{id}` and the `SaleResponse`.

#### Listing sales

`GET /sales` lists an organization's sales **newest first, in chunks of 20 summaries**, built for up to millions of sales per organization. Each item is the sale header without its lines (those come from `GET /sales/{id}`):

```json
{ "items": [ { "id": "…", "organizationId": "…", "createdBy": "Ann Admin", "createdAt": "2026-10-20T09:00:00",
               "lineCount": 2, "total": 12.50 } ],
  "nextCursor": "MjAyNi0xMC0yMFQwOTowMHw0MDAw…" }
```

The next chunk is `GET /sales?after=<nextCursor>`, repeated until `nextCursor` is `null`. The SUPER_ADMIN adds the same `organizationId` to every request. The cursor is opaque: pass it back unchanged (an invalid one is 400 `errors.after`).

How it stays fast at any depth (measured on 1,000,000 sales with 3,000,000 lines in one organization: every chunk under 0.3 ms in the database):

- **Keyset pagination**: the cursor is the last sale's `(created_at, id)`. A chunk reads the next 21 entries of the index on `(organization_id, created_at)` (the 21st only tells whether more follow), so chunk 50,000 costs the same as the first. The order is `created_at desc, id desc`: the id breaks ties between sales created at the same time, and new sales arriving while someone scrolls cause no duplicates or skips.
- **One query per chunk**: the 20 sale headers, which carry their own `total` and `lineCount` (V6). Lines are never read, so the cost doesn't depend on how many lines a sale has.
- **No total**: counting up to millions of sales per organization would cost far more than the chunk itself.

| Method & path | Body | Success | Notable errors |
|---|---|---|---|
| `POST /sales` | `{lines: [{articleId, quantity}]}` | 201 + `Location`: the sale (ADMIN, REGULAR) | 400 validation (see above) · 403 SUPER_ADMIN |
| `GET /sales[?after=…]` | | 200: a chunk of the caller's organization's sales (ADMIN, REGULAR) | 400 `organizationId` passed · 400 invalid `after` |
| `GET /sales?organizationId=…[&after=…]` | | 200: a chunk of that organization's sales (SUPER_ADMIN) | 400 `organizationId` missing or malformed · 404 unknown organization · 400 invalid `after` |
| `GET /sales/{id}` | | 200 | 404 (also for another organization's sale) · 400 malformed id |

### Articles

Two kinds of articles, both served by the same endpoints (ADMIN and REGULAR only; the SUPER_ADMIN gets 403, the catalog is for the store client):

- **Common articles** (`organizationId` null): the sample catalog (`ART-0001` …), seen by every organization, with unlimited stock (`stock` null). Nobody changes them through the API (403).
- **An organization's own articles**: seen only by its members (another organization's article is 404, like a missing one). Its **ADMINs** create, edit and delete them; REGULARs only read. The code is generated per organization (`A-000001`, `A-000002`, …) from a counter that never goes back, also after a delete; the stock is a whole number ≥ 0.

`GET /articles` returns the visible catalog (common + own) in chunks of 20, sorted by `code`, for infinite scrolling. The first request has no cursor and also returns `total`:

```json
{ "items": [ { "id": "…", "organizationId": "…", "code": "A-000001", "description": "Fountain pen", "price": 14.90, "stock": 12 },
             { "id": "…", "organizationId": null, "code": "ART-0001", "description": "Ballpoint pen, black", "price": 1.20, "stock": null } ],
  "nextCursor": "QVJULTAwMTl8…", "total": 201 }
```

The next chunk is `GET /articles?after=<nextCursor>`, which returns only `items` and `nextCursor`. Repeat until `nextCursor` is `null`. The cursor is opaque (base64url of the last row's code and id); an invalid one is 400 `errors.after`.

This is keyset pagination on `(code, id)` (index `ix_article_code_id`): a code may repeat (a common article and an own one, or two organizations), so the id breaks ties. Each chunk costs the same however far you scroll, and articles added or removed meanwhile cause no duplicates or skipped rows. The one extra row tells whether another chunk follows. The total is counted only on the first request. `inStock=true` keeps only articles that can be sold (stock above 0 or unlimited): the New sale dropdown uses it.

`POST /articles` (ADMIN) takes `{description, price, stock}`: description not blank (≤ 255 characters, trimmed), price 0 … 9,999,999,999.99 with at most 2 decimals, stock a whole number ≥ 0. Id, code and organization (the caller's) are set by the server; sending `code` or `organizationId` is an unknown field (400). `PATCH /articles/{id}` (ADMIN) takes the same fields, all optional (absent = unchanged, explicit `null` = 400); the code can't be changed. Past sales keep the price they were made at. `DELETE /articles/{id}` (ADMIN) only deletes an article never sold (409 otherwise: sale lines keep referring to theirs).

**Stock and sales:** closing a sale takes the sold pieces out of the articles' stock (unlimited stays unlimited). The articles are locked (`SELECT … FOR UPDATE`, in id order) until the sale is saved, so concurrent sales of the same article take turns, and an edit locks the article the same way. Lines are checked one by one: the first line that needs more than is left fails the whole sale (400 `lines[i].quantity` = `only <n> left in stock for this line`, nothing saved, no stock changed).

| Method & path | Body | Success | Notable errors |
|---|---|---|---|
| `GET /articles[?after=…]` | | 200: a chunk (first one + `total`) of the common and own articles (ADMIN, REGULAR) | 400 invalid `after` · 403 SUPER_ADMIN |
| `GET /articles?q=<text>[&inStock=true][&after=…]` | | 200: the same, only matches of the text (and sellable ones); `total` = number of matches | 400 invalid `after` · 403 SUPER_ADMIN |
| `GET /articles/{id}` | | 200: a common or own article | 404 (also another organization's) · 400 malformed id |
| `POST /articles` | `{description, price, stock}` | 201 + `Location`: the article, code `A-nnnnnn` (ADMIN) | 400 validation · 403 REGULAR/SUPER_ADMIN |
| `PATCH /articles/{id}` | any of `{description, price, stock}` | 200: the article (ADMIN) | 400 validation · 403 common article or REGULAR · 404 |
| `DELETE /articles/{id}` | | 204 (ADMIN) | 409 sold · 403 common article or REGULAR · 404 |

#### Search

`q` keeps only the articles whose **description or code contains the text**, ignoring case (`pen` finds "Ballpoint pen, black" and "Pencil, red"; `0042` finds `ART-0042`). Surrounding blanks are ignored and a blank `q` means no search. `%` and `_` are searched as plain characters. Pass the same `q` on every request of a scroll. There is no typo tolerance and no ranking: matches come in `code` order, like the full list.

It runs on Postgres alone, with no search engine. The `pg_trgm` extension (bundled with Postgres) indexes description and code by trigrams (V5), which serves `ILIKE '%text%'`. Measured on 100,000 articles: about 0.3 ms per chunk and 0.1 ms for the count with the index, against about 110 ms for a full scan. Trigrams need 3 characters, so 1–2 letter searches scan the table, about 100 ms at 100k rows. After a large bulk import, run `VACUUM ANALYZE sales.article` (or let autovacuum run): newly inserted rows wait in the GIN index's pending list until then, and the planner may avoid the index meanwhile.

## Errors

Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `application/problem+json` body:

```json
{ "type": "about:blank", "title": "Conflict", "status": 409,
  "detail": "Username 'olivia.bennett' is already taken", "instance": "/users" }
```

Validation errors (400) add an `errors` map with fixed English messages, independent of the server's locale:

```json
{ "status": 400, "detail": "Validation failed",
  "errors": { "password": "it must not be blank", "role": "it is not a recognized field" } }
```

| Status | When |
|---|---|
| 400 | Invalid body, unknown field, malformed UUID |
| 401 | Bad credentials at login. Also a missing, malformed, expired, foreign or revoked token, or a deleted user; these carry a `WWW-Authenticate: Bearer` header. |
| 403 | The role may not use this endpoint, the action is forbidden (delete yourself, change the SUPER_ADMIN username, change a common article), or a browser request comes from an origin not allowed by CORS |
| 404 | Missing, or outside the caller's reach |
| 409 | Duplicate username or organization name, last ADMIN of an organization, deleting a sold article, or a concurrent change that hit a DB constraint |
| 500 | Anything unexpected (database down, a bug): a generic message, details only in the log |

## Logging

Plain text lines on standard output (Render's *Logs* tab). **No personal data:** users, organizations and sales appear by id; names, surnames, usernames, passwords and request messages never do. The one exception is the username tried in a failed login.

| Level | When | Example |
|---|---|---|
| INFO | A workflow starts: organization create/rename, user create, own profile update, sale closing, article create/update/delete | `Sale closing started: by <user id>, organization <id>, 3 lines` |
| INFO | It is **committed**; written after the commit, so it only appears for changes really stored | `Sale closed: id <id>, organization <id>, 3 lines, total 37.20` |
| INFO | Nothing to change (same organization name, profile update without differences) | `Profile update: user <id> unchanged` |
| WARN | A workflow is rejected: status and field only, never the message (it may quote user input) | `User creation rejected: by <id>, 409 CONFLICT` |
| WARN | Failed login (possible password guessing) | `Login failed: username 'somebody'` |
| WARN | At startup, outside the `local`/`test` profiles: `STORE_REQUIRE_HTTPS` not true, or `STORE_CORS_ALLOWED_ORIGINS` empty | |
| ERROR | A DB constraint hit (answered 409: a race, or a bug the 409 would otherwise hide), with stack trace | `Constraint violation on POST /users (user <id>): answered 409` |
| ERROR | Any unexpected exception (answered 500), with stack trace | `Unexpected error on POST /sales (user <id>)` |
| ERROR | A validation constraint without a fixed English message (the localized default is returned) | |

Profile updates log the **names** of the changed fields (`changed [name, password (all sessions revoked)]`), never their values. Client mistakes (malformed body, bad UUID or cursor, expired token) are answered without logging.

## Database

The schema is owned by **Flyway** (`src/main/resources/db/migration`). Hibernate runs with `ddl-auto=validate`, so the app won't start if the entities and the tables disagree.

One database, **one Postgres schema per module**, matching the Java packages:

| Schema | Java package | Tables |
|---|---|---|
| `identity` | `com.example.store.identity` | `organizations`, `users` |
| `sales` | `com.example.store.sales` | `article`, `article_code_counter`, `sale`, `line` |

Entities name their schema explicitly (`@Table(schema = "identity", ...)`) and SQL always qualifies tables (`identity.users`). Foreign keys across schemas are allowed. Flyway keeps a single history (`public.flyway_schema_history`) for the whole database.

| Migration | Content |
|---|---|
| `V1__create_schemas.sql` | Schemas `identity` and `sales` |
| `V2__create_organizations.sql` | `identity.organizations(id, name)`, name unique; functions `identity.purge_organization` / `identity.purge_rows` (see [Purging an organization](#purging-an-organization-manual-only)) |
| `V3__create_users.sql` | `identity.users` with all its columns and the constraints listed under [Concepts](#users-and-roles): role check, SUPER_ADMIN ⇔ no organization, at most one SUPER_ADMIN, FK to `organizations` (`ON DELETE RESTRICT`), unique `username` plus a unique index on `lower(username)` |
| `V4__create_sales.sql` | `sales.article` (unique `code`, `price ≥ 0`), `sales.sale` (`organization_id` NOT NULL, FK to `identity.organizations` `ON DELETE RESTRICT`, index on `(organization_id, created_at)`), `sales.line` (`quantity > 0`, `price_at_sale_time`, `total`; FK to `sale` `ON DELETE CASCADE`, FK to `article` `ON DELETE RESTRICT`, indexes on both FKs) |
| `V5__article_search.sql` | Extension `pg_trgm` (in `public`) and trigram GIN indexes on `sales.article` `description` and `code`, for the [article search](#search) |
| `V6__sale_totals_and_seller.sql` | `sales.sale` `total` (≥ 0), `line_count` (≥ 0), `created_by` (seller's "name surname", text, no FK). Added nullable, backfilled from the lines (`created_by` = `unknown`), then made NOT NULL |
| `V7__password_reset_links.sql` | `identity.password_reset_link`: one live link per user (unique `user_id`, FK `ON DELETE CASCADE`), SHA-256 of the secret (unique), `created_at`/`expires_at` (`timestamptz`). The first migration added after the hosted database existed |
| `V8__article_organization_and_stock.sql` | `sales.article` `organization_id` (nullable: null = common; FK `ON DELETE RESTRICT`) and `stock` (≥ 0; required when `organization_id` is set, null = unlimited); `uk_article_code` replaced by unique `(organization_id, code)` plus a partial unique index on `code` for the common articles, index `(code, article_id)` for the keyset; `sales.article_code_counter(organization_id, last_number)` for the generated codes |

Rules: every entity change needs a migration, and once a real deployment exists a migration that was already applied there is never edited (a new `V<n>__*.sql` instead).
Until a first real deployment exists, a change either goes into the last script or into a new one, decided case by case (V1–V4 are a compacted history, V5 and V6 were added on top). When a script is edited, a database migrated with its old version fails Flyway validation at startup and has to be recreated (`docker compose down -v`). After deleting or renaming a migration, build with `mvnw clean`: stale copies in `target/classes` otherwise make Flyway fail with "more than one migration with version N".

### Purging an organization (manual only)

No endpoint deletes an organization. It is done by hand in the database:

```sql
SELECT * FROM identity.purge_organization('<organization id>');
```

In one transaction (all or nothing), it deletes the organization and **every row that references it, directly or through other tables**: today its users, its sales and their lines. The deleted users' tokens stop working immediately, because every request re-checks that the user still exists.

- The tables are not listed anywhere: at run time the purge walks the foreign keys in the Postgres catalog, starting from `identity.organizations`, and deletes the deepest rows first. A table added later is purged automatically.
- Foreign keys `ON DELETE SET NULL` / `SET DEFAULT` are not followed: those rows are kept and Postgres clears the reference.
- Only references *towards* the organization are followed: the organization's own articles (and their code counter) go, the common articles that lines point to stay.
- A cycle of foreign keys (e.g. a self-referencing table) makes the purge fail with "cyclic foreign keys", and nothing is deleted. Such a table will need explicit handling.
- It returns the deleted rows per table (`identity.organizations | 1`, `identity.users | 4`, `sales.line | …`, `sales.sale | …`). An unknown id deletes nothing.

Around it:

- A plain `DELETE FROM identity.organizations` fails while anything references the organization (all foreign keys to it are `RESTRICT`): the purge is the one-command way.
- Only the functions' owner (the role running the migrations) and superusers may run the purge: `EXECUTE` is revoked from `PUBLIC`.
- Sales, lines and users can also be deleted or truncated directly from a database console, as long as the foreign keys allow it. There are no triggers. For example:
  - `DELETE FROM sales.line WHERE line_id = '…'` removes one line; nothing checks that the sale keeps at least one.
  - `TRUNCATE sales.sale` fails while lines exist. `TRUNCATE sales.sale CASCADE` also empties `sales.line`.
  - `TRUNCATE … CASCADE` follows every foreign key: `TRUNCATE sales.article CASCADE` empties all lines too, and `TRUNCATE identity.organizations CASCADE` also empties users (including the SUPER_ADMIN), sales and lines. Locally, the app recreates the SUPER_ADMIN and the sample data on the next start.
  - Deleting users bypasses the application's rules (last ADMIN, SUPER_ADMIN).
- The application itself never deletes sales or lines. In a deployment, the application's database role should have no `DELETE` on `sales.*`, so that a bug can't either.

## Project structure

```
src/main/java/com/example/store
├── api/                request/response DTOs (records) of every endpoint, plus Role; depends on no other package
│   └── auth/ user/ organization/ article/ sale/
├── identity/           module "identity" (DB schema identity): who you are and what you may do
│   ├── auth/           login, token issuing & verification, security rules
│   │   ├── SecurityConfig                  filter chain, role gates, JWT encoder/decoder, password encoder
│   │   ├── UserJwtAuthenticationConverter  per-request user reload, revocation check
│   │   ├── AuthController / AuthService    POST /auth/login
│   │   ├── TokenService                    builds and signs the JWT
│   │   └── AuthenticatedUser               the caller, injected with @AuthenticationPrincipal
│   ├── user/           users: controller → service → dao → repository; UserMapper (entity → DTO)
│   │   ├── UserAccessPolicy                who can see / delete whom
│   │   └── PasswordHasher                  BCrypt rules (72 bytes, constant-time login)
│   ├── organization/   organizations: controller → service → dao → repository; OrganizationMapper
│   └── bootstrap/      SuperAdminInitializer (always), DevDataSeeder (local profile)
├── sales/              module "sales" (DB schema sales): Article, Sale 1—N Line; controller → service → dao → repository; SalesMapper
│   └── bootstrap/      DevArticleSeeder (local profile)
└── common/             shared by all modules: ApiException + ApiExceptionHandler (ProblemDetail errors)
```

Each module is a top-level package with its own DB schema; each feature package inside it is layered as Controller → Service → Dao → Repository. Only the Dao talks to the Spring Data repository. DTOs live in `api` and never see entities: each feature package converts its entities with a small `*Mapper`.

Code style: the repo-root `.editorconfig` holds the IntelliJ settings (tabs, 120 columns, Spring-style `else`/`catch` on a new line). A parameter list that doesn't fit on one line, whether a record, constructor or method, gets one parameter per line, with `)` on its own line. IntelliJ's *Reformat Code* (Ctrl+Alt+L) applies it; fluent builder chains that keep their own indentation sit between `// @formatter:off` and `// @formatter:on`.

## Tests

- Run them with `./mvnw test`. Docker is required, because each run starts a throwaway `postgres:17` container through Testcontainers.
- Integration tests extend `IntegrationTestSupport`:
  - full application, MockMvc with the real security filters, and the `test` profile (`src/test/resources/application-test.properties`);
  - the database is reset to just the SUPER_ADMIN (no sales, no articles) before each test, by purging every organization with `identity.purge_organization` (sales can't be deleted any other way) and then deleting the articles;
  - `bearer(user)` returns a real signed token.

| Test class | Covers |
|---|---|
| `AuthControllerTests` | Login; token contents; malformed, tampered, foreign-key, expired, wrong-issuer and no-expiry tokens; deleted user cut-off; revocation on password change |
| `UserControllerTests` | The full role × endpoint matrix for users: cross-organization 404s, last-ADMIN 409, validation |
| `OrganizationControllerTests` | Organization CRUD, no delete through the API (405), SUPER_ADMIN-only access |
| `OrganizationPurgeTests` | `identity.purge_organization` directly: per-table counts, nothing else touched, unknown id, purged users' tokens rejected, `EXECUTE` not granted to `PUBLIC`, tables created later (new schema, two levels deep, composite key, below `sales.sale`, `SET NULL` kept), cycle aborts with nothing deleted |
| `SaleControllerTests` | `GET /sales` and `GET /sales/{id}` per role, on the SQL fixture `src/test/resources/sales/sales-fixture.sql` (3 organizations, 3 sales): organization scoping, ordering, summaries (line count and total, also for a sale without lines), price kept at sale time, 404/400/401, `DELETE` 405; scrolling 45 sales with `created_at` ties (chunks 20/20/5, each sale once, never back in time), invalid cursors |
| `ArticleControllerTests` | `GET /articles`: chunks of 20 in code order, cursor, total only on the first chunk, exactly-full last chunk, empty catalog, same catalog for every organization, 403 SUPER_ADMIN, 401; search on description or code (any case, trimmed, blank = none), search results in chunks with their own total, `%`/`_` literal |
| `UserAccessPolicyTests` | Unit tests of the per-target rules |
| `SuperAdminInitializerTests` | Bootstrap: creation, idempotency, inconsistent states |
| `DevDataSeederTests`, `DevArticleSeederTests` | Sample data shape and idempotency |
| `CorsTests` | Preflight and actual requests from allowed and foreign origins |
| `HttpsRequirementTests` | With `require-https=true`: HTTP redirected, HTTPS served with HSTS. Runs in its own Spring context. |

## Known limitations

These are deliberately out of scope for now:

- No refresh tokens. A client logs in again every hour.
- No pagination on `GET /users` and `GET /organizations`.
- Organization names are case-sensitive (`Organization_1` ≠ `organization_1`). Usernames are not.
- Usernames have no format rules beyond being non-blank. Any characters are accepted after trimming and lower-casing.
- The password policy is length only. There is no check against common or breached passwords.
- The SUPER_ADMIN "master console" UI does not exist yet. The API it needs is already there.
