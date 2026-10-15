# Store — project notes for Claude

This file is loaded automatically at the start of every Claude Code session in this folder.
**Claude: keep it current.** After any meaningful step (feature added, decision made, problem solved, next step changed), update the relevant sections below — especially *Progress log* and *Next steps*. Keep entries short.

## Project layout (monorepo, git root = `store/`)
- `backend/` — Spring Boot API (everything below in *Project*, *Infrastructure*, *Domain* is relative to `backend/`). Docs: `backend/README.md`.
- `frontend/` — two browser apps + shared code (see *Frontend*). Docs: root `README.md`.
- `.run/` — shared IntelliJ run configs: **Backend (local)** (Maven via wrapper, working dir `backend/`), **Frontend client (dev)**, **Frontend master console (dev)** (npm), **Store (all)** (compound of the three). IntelliJ opens `store/` as the project; the Maven project is `backend/pom.xml`.
- `.github/workflows/ci.yml` — job `changes` (plain `git diff` vs PR base / previous push, no third-party action) outputs `backend`/`frontend`; then two parallel chains, each test job `needs` only its own build: `backend-build` → `backend-test` (working dir `backend/`, only if `backend/**` changed), `frontend-build` (`npm ci && npm run build`) → `frontend-test` (`npm ci && npm test`) in `frontend/` (only if `frontend/**` changed). Workflow changes, manual runs, unknown base → both; docs-only → none. Skipped jobs satisfy required checks (why not `paths:` filters).

## Project (backend)
- Spring Boot **4.1.1** app, Java **17**, Maven (use the wrapper: `./mvnw` / `mvnw.cmd`, from `backend/`)
- Package: `com.example.store`, entry point `src/main/java/com/example/store/StoreApplication.java`
- Dependencies: Spring Web MVC, Spring Data JPA, PostgreSQL driver, Flyway, Validation, Spring Security + OAuth2 Resource Server (JWT)
- **Run locally:** IntelliJ run configuration **Backend (local)**, or `cd backend && mvnw spring-boot:run -Dspring-boot.run.profiles=local` — the `local` profile loads the git-ignored `src/main/resources/application-local.properties` (JWT secret, super admin password/name/surname, seed password, CORS origins 5173/5174) and enables `DevDataSeeder`. Without these values startup fails on purpose.
- Config: `src/main/resources/application.properties` — no datasource URL/credentials; they come from `compose.yaml` (see Infrastructure)

## Frontend
- `frontend/` is one npm project (`package.json`: `dev:client` → :5173, `dev:console` → :5174, `build` → `frontend/dist/{client,master-console}`). Deps: **Preact 11** + **Vite 8** only (JSX via Vite's built-in Oxc: `oxc.jsx.importSource = 'preact'` in `vite.app.js`, no plugin). Node 24 installed.
- `client/` = ADMIN + REGULAR app, `master-console/` = SUPER_ADMIN app; each refuses the other roles at login (UI convenience — the backend enforces everything). `shared/`: `api.js` (fetch, `ApiError` from ProblemDetail, token in sessionStorage, auto-logout on expiry/401), `hooks.js` (hash routing, `useLoad`, `useSubmit`), `ui.jsx` (login, shell, profile, user table/page, create-user form, `Field` with optional `icon` drawn inside the input, `PasswordField` = eye / eye-off inline-SVG toggle (aria-label "Show/Hide password"); `UserPage`/`ProfilePage`/`UserDetails` `showId` — off everywhere in the client, on in the console; `PasswordField` on every password input incl. login), `style.css`.
- Apps call the backend directly (`VITE_API_URL`, default `http://localhost:8080`) → exercises CORS. Forms do no client-side validation on purpose: backend messages are shown as is.
- Tests: `npm test` = Vitest 5 + happy-dom (`vitest.config.js`), fake backend via `test/helpers.js` (`fakeBackend`, `fakeJwt`, `loginResponse`, `problem`, `sentBodies`, `mount`/`fill`/`submit`/`click`/`goTo`/`settle`), cleanup in `test/setup.js`; rendering with `preact/test-utils` `act` (no Testing Library). Each app = `src/App.jsx` (exported `App`, tested by `App.test.jsx`) + `src/main.jsx` (render only). 37 tests.
- Manual testing: browser walkthroughs via the Claude-in-Chrome extension (user was told to leave the window open). Use condition-based waits, override `window.confirm`; don't put "password"/"token" in result keys (redacted).

## Infrastructure (local dev)
- Containerized with **Docker Compose** (`backend/compose.yaml`, with `name: store` so containers/volume keep the `store_` prefix regardless of folder name). Plan: add RabbitMQ, Elasticsearch and other services there as needed, one file for the whole stack.
- `spring-boot-docker-compose` (dev-only, optional) starts the compose services when the app runs and auto-configures connections (`lifecycle-management=start-only`: containers keep running after the app stops).
- Postgres 17: db/user/password `store`/`store`/`store` (throwaway dev values), port 5432, named volume `postgres-data`.
- Manual control: `docker compose up -d` / `docker compose down` (add `-v` to wipe data).
- Docker Desktop + WSL2 installed 2026-10-15. Docker CLI lives in `C:\Program Files\Docker\Docker\resources\bin` (may not be on PATH in older shells).
- **Schema is managed by Flyway** (`src/main/resources/db/migration/V<n>__<description>.sql`), Hibernate runs with `ddl-auto=validate` (startup fails if entities and tables disagree). Every entity change needs a new migration script; never edit a migration that has already been applied/merged. Required columns on tables with data: add nullable → backfill → `SET NOT NULL` (or use a `DEFAULT`). No baseline config (removed): a non-empty DB without Flyway history fails on purpose. After deleting/renaming a migration, build with `mvnw clean` (stale copies in `target/classes` → "more than one migration with version N"). IntelliJ's Database tool shows a cached snapshot: refresh it (Ctrl+F5) after the app migrates.
- **Modules = top-level packages = Postgres schemas** (user's decision 2026-10-15: one database, one schema per module): `identity` (`com.example.store.identity.{auth,user,organization,bootstrap}`, tables `identity.organizations`/`identity.users`), `sales` (schema created empty; package `com.example.store.sales` to come). `common` stays shared at top level. Entities use `@Table(schema = ...)`, SQL always schema-qualified; cross-schema FKs allowed; one Flyway history in `public`. New module → `CREATE SCHEMA` migration + same-named package.
- Tests: compose support is skipped in tests; instead `TestcontainersConfiguration` (src/test) starts a throwaway `postgres:17` via `@ServiceConnection`. Integration tests extend `IntegrationTestSupport` (SpringBootTest + MockMvc + Testcontainers + profile `test` from `src/test/resources/application-test.properties`). All share one context/DB, reset before each test to just the SUPER_ADMIN; helpers `organization()`, `admin()`, `regular()`, `bearer(user)` (real token), `perform(user, request[, json])`. Docker must be running for `mvnw test`.

## Repo & environment
- GitHub: https://github.com/mattrcc95/store (private), default branch `main`, remote `origin`
- Git identity (repo-local): `mattr` / mattrcc95@gmail.com
- OS: Windows 11. GitHub CLI installed at `C:\Program Files\GitHub CLI\gh.exe` (logged in as `mattrcc95`); may not be on PATH in older shells
- Don't commit secrets (DB passwords etc.) — use env vars or an ignored local properties file

## Conventions / preferences
- Layering per feature package (e.g. `com.example.store.identity.user`): Controller → Service → Dao → Repository (Spring Data JPA). Only the Dao touches the repository.
- Request/response DTOs are records; validate with Bean Validation (`@Valid`, `@NotNull`). Errors returned as `ProblemDetail` by `common/ApiExceptionHandler` (400 validation with an `errors` map, 404 not found).
- Test classes must end in `Tests`/`Test` (surefire doesn't run `*IT`).
- Don't commit/push unless the user asks.
- Git workflow: each feature is developed on its own branch created from `main`, then pushed and merged via PR. CI runs on PRs into `main` and on pushes to `main` (not on plain feature-branch pushes — user's choice).

## Domain
- Paths like `auth/…`, `user/…`, `bootstrap/…` below are under `com.example.store.identity`.
- **Organization**: table `identity.organizations` (`id` UUID, `name` unique ≤100). Package `identity.organization`.
- **User**: table `identity.users` (`user` is reserved in Postgres); `id` UUID, `name`, `surname`, `username` (unique), `password_hash`, `role`, `organization_id` (FK, `ON DELETE RESTRICT`), `token_version`.
- **Roles** (`user/Role`): `SUPER_ADMIN` — exactly one, username `m.ricci`, no organization (DB CHECK + partial unique index); `ADMIN` and `REGULAR` — always in one organization. An organization may have only ADMINs; it always keeps ≥1 ADMIN once it has one (only lost by deleting the organization).
- **Permissions**: role gates in `auth/SecurityConfig`; per-target rules in `user/UserAccessPolicy` (users outside the caller's reach → 404, not 403). Nobody modifies other users (no `PATCH /users/{id}`).
  - SUPER_ADMIN: all `/organizations` CRUD; `POST /users` creates an ADMIN (`organizationId` required); sees/deletes any user except himself; deleting the last ADMIN of an org → 409 (use `DELETE /organizations/{id}`, which deletes the org with all its users).
  - ADMIN: `POST /users` creates a REGULAR in own org (`organizationId` must be absent); `GET /users`, `GET/DELETE /users/{id}` only for REGULARs of own org.
  - REGULAR: only `/users/me`.
  - Everybody: `GET/PATCH /users/me` (name, surname, username, password; SUPER_ADMIN can't change username → 403).
- **Auth (stateless JWT)**: `POST /auth/login` {username, password} → `{accessToken, tokenType: Bearer, expiresIn: 3600}`; HS256 via Spring's `JwtEncoder`/`JwtDecoder` (Nimbus), secret `store.jwt.secret` = env `STORE_JWT_SECRET` (≥32 bytes, else startup fails), TTL 1h, issuer `store`, zero clock skew. Claims: `sub` = user id, `username`, `role`, `organizationId`, `ver` = token_version. `UserJwtAuthenticationConverter` reloads the user on **every request**: deleted user or `ver` ≠ token_version → 401; role/org always from DB. Password change bumps `token_version` = logout everywhere (client must log in again). Unknown user and wrong password give the same 401 (with a dummy BCrypt check for timing). 401/403 from the filter chain are forwarded (lambdas in `SecurityConfig`) to `ApiExceptionHandler` and rendered as ProblemDetail.
- **Bootstrap**: `bootstrap/SuperAdminInitializer` (always): creates `m.ricci` if no SUPER_ADMIN exists (env `STORE_SUPER_ADMIN_PASSWORD`/`_NAME`/`_SURNAME`), never overwrites an existing one, fails startup on inconsistencies. `bootstrap/DevDataSeeder` (`local` profile only): if no organizations exist, creates `organization_1..5`, each 1 ADMIN + 3 REGULAR (`firstname.lastname`, password `store.dev-seed.password`).
- Passwords: `user/PasswordHasher` wraps the delegating `PasswordEncoder` (BCrypt → `{bcrypt}...`, bean in `auth/SecurityConfig`) and enforces the policy on every new password: ≥8 characters, ≤72 UTF-8 bytes (BCrypt limit) → 400; login doesn't apply it (too long → 401). Never returned by the API.
- Usernames are case-insensitive: `User.normalizeUsername` (strip + lowercase ROOT) in the entity constructor/setter and in `UserDao` lookups; DB backstop unique index on `lower(username)` (V3). Duplicate (any case) → 409.
- HTTPS/CORS (`auth/SecurityProperties`, `store.security.*`): `require-https` (env `STORE_REQUIRE_HTTPS`, default false for local dev, must be true in deployments) redirects HTTP→HTTPS; `server.forward-headers-strategy=native` for TLS-terminating proxies; HSTS on HTTPS (Security default). `cors-allowed-origins` (env `STORE_CORS_ALLOWED_ORIGINS`, empty = none; local profile allows localhost:5173/5174): GET/POST/PATCH/DELETE, headers Authorization/Content-Type, exposes Location/WWW-Authenticate, no credentials.
- Migrations: `V1__create_schemas.sql` (`identity`, `sales`), `V2__create_organizations.sql`, `V3__create_users.sql` (all columns + constraints, incl. unique index on `lower(username)`). They replace the former V1–V4 (pre-production, branch `flyaway-alignment`; table definitions verified identical via `pg_dump -s` diff before the move to schema `identity`); DBs built with the old scripts must be recreated (`docker compose down -v`).
- Request bodies are strict: `spring.jackson.deserialization.fail-on-unknown-properties=true` → unknown field (e.g. `role` in PATCH /me) gives 400 `errors.<field>`. Partial update: absent fields unchanged, explicit `null` → 400 via `@JsonSetter(nulls = FAIL)` on setter-based `UserPatchRequest`. Malformed UUID → 400.
- Errors: business code throws `common/ApiException` (factories `invalidField`/`unauthorized`/`forbidden`/`notFound`/`conflict`), no per-case exception classes. Daos expose `getById` (throws 404) next to `findById` (Optional). `DataIntegrityViolationException` (constraint race) → 409. Create/patch strings must be non-blank (`@NotBlank` / `@Pattern` on the patch class, which allows absent fields).
- `backend/README.md` documents the whole user/auth/organization mechanism, root `README.md` the project and the frontend — keep both in sync with behavior changes.
- Spring Data derived queries on the user's organization use `Organization_Id` (explicit traversal), because `User.getOrganizationId()` would otherwise be mistaken for a property.
- Validation messages are fixed English strings mapped per constraint code in `ApiExceptionHandler` (e.g. `NotNull` → "it must not be null", `NotBlank` → "it must not be blank"); the JVM locale here is Italian, so never rely on default Hibernate Validator messages.
- `src/main/resources/sample-curls.txt` — local, git-ignored curl cheat sheet for manual testing.

## Progress log
- 2026-10-15 — Initial commit of the generated Spring Boot project; created private GitHub repo and pushed `main`. Added this CLAUDE.md.
- 2026-10-15 — Chose Docker Compose for local infra. Installed Docker Desktop + WSL2; added `compose.yaml` (Postgres), `spring-boot-docker-compose` dependency, JPA settings. Project compiles.
- 2026-10-15 — After reboot: verified end-to-end — `mvnw spring-boot:run` starts the `store-postgres-1` container, Hikari connects (Postgres 17.11), app starts on :8080. Committed & pushed the DB setup.
- 2026-10-15 — Added Testcontainers (spring-boot-testcontainers + Testcontainers 2.x postgresql module); `contextLoads` passes against a container DB.

- 2026-10-15 — Added User entity + CRUD API (layered, validated, `spring-boot-starter-validation`), 7 MockMvc tests on Testcontainers; verified live with curl against compose Postgres. Not committed yet (user's request).
- 2026-10-15 — Validation messages now locale-independent English; update switched from full `PUT` to partial `PATCH`.
- 2026-10-15 — Added GitHub Actions CI (`.github/workflows/ci.yml`): job `build` (`mvnw package -DskipTests`) → job `test` (`mvnw test`, needs build; Testcontainers uses the runner's Docker). JDK 17 Temurin, Maven cache. Triggers: push to `main`, `pull_request` into `main`, manual. Set `mvnw` executable bit in git (`git update-index --chmod=+x`).
- 2026-10-15 — Branch `flyway-migrations`: introduced Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`), `V1__create_users.sql` = current `users` table, `ddl-auto=validate`. Local dev DB baselined at V1 (data kept). Merged to `main` (PR #1).
- 2026-10-15 — Branch `jwt-auth` (recreated from `main`): username/password work restored + `V2__add_username_and_password.sql`; 14 tests pass; V2 verified on dev DB with existing rows. Not committed.
- 2026-10-15 — On `jwt-auth`: stateless JWT login, roles (SUPER_ADMIN/ADMIN/REGULAR), organizations table + SUPER_ADMIN-only CRUD, `/users/me`, per-request user/token-version check, super admin initializer, local dev seeder, V3 migration. Local DB wiped (`down -v`) and reseeded (m.ricci + 5 orgs × 4 users). 52 tests pass; verified live with curl per role. Not committed yet.
- 2026-10-15 — Refactor on `jwt-auth`: single `ApiException` instead of 9 exception classes, security plumbing folded into `SecurityConfig`, `IntegrationTestSupport` base class for tests; fixed blank strings (incl. empty password) being accepted, constraint races now 409. Added `README.md`. 50 tests pass. Not committed yet.
- 2026-10-15 — Hardening on `jwt-auth`: password policy (≥8 chars), case-insensitive usernames (+ V4 migration, applied to dev DB), configurable HTTPS redirect + HSTS + forwarded headers, CORS allow-list. 60 tests pass; verified live (mixed-case login, CORS preflight). Committed (`9db2d46`) and pushed to `origin/jwt-auth`; PR not opened yet.
- 2026-10-15 — Added shared IntelliJ run configuration `.run/Store (local).run.xml` (Maven, via wrapper: `spring-boot:run -Dspring-boot.run.profiles=local`); user confirmed it works.
- 2026-10-15 — `jwt-auth` merged into `main` by the user (PR #2).
- 2026-10-15 — Branch `frontend`: repo reorganized into `backend/` + `frontend/` (history kept, local DB kept via compose `name: store`); Preact + Vite apps `client` and `master-console` with `shared/`; CI + run configs updated; backend 60 tests pass from `backend/`. Browser walkthrough of both apps passed (all role flows); it found and fixed a hash-routing bug (route read before post-login `navigate`). UX: users opened from an organization page route under it (`#/organizations/<id>/users/<id>`), friendly last-ADMIN message.
- 2026-10-15 — On `frontend`: CI split into 4 jobs (backend/frontend build → test, parallel chains); added frontend test suite (Vitest + happy-dom, 33 tests, mutation-checked); apps split into `App.jsx` + `main.jsx`.
- 2026-10-15 — On `frontend`: eye-icon show/hide toggle inside every password field (login, create user, own profile); client no longer displays user ids anywhere (still used in URLs/requests). 37 frontend tests.
- 2026-10-15 — On `frontend`: CI runs only the chains whose folder changed (`changes` job); script logic checked locally on 7 scenarios + real commits.
- 2026-10-15 — PR #3 merged. Branch `flyaway-alignment`: investigated "tables missing in IntelliJ" — Flyway did create them (Hibernate never creates tables, `ddl-auto=validate`); the IntelliJ datasource (created 12:30, before V3) showed a stale introspection snapshot until the reconnect after `down -v`. Squashed V1–V4 into `V1__create_organizations` + `V2__create_users`, removed baseline config and the placeholder-hash test. 59 backend tests pass. Then (user decision) one schema per module: `identity` package + schema (auth/user/organization/bootstrap moved under `com.example.store.identity`), empty `sales` schema; 59 tests pass. Committed, pushed, PR opened into `main`. IntelliJ: data source → Schemas tab must include `identity`/`sales` (only the current schema `public` is introspected by default).

## Next steps
- PR `flyaway-alignment` → `main`: merge when green; then everyone recreates the local DB (`docker compose down -v`) after merge
- Out of scope so far: refresh tokens, login rate limiting (top remaining security item), pagination
- Define further entities/endpoints for the store
