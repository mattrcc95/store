# Store — project notes for Claude

This file is loaded automatically at the start of every Claude Code session in this folder.
**Claude: keep it current.** After any meaningful step (feature added, decision made, problem solved, next step changed), update the relevant sections below — especially *Progress log* and *Next steps*. Keep entries short.

## Project
- Spring Boot **4.1.1** app, Java **17**, Maven (use the wrapper: `./mvnw` / `mvnw.cmd`)
- Package: `com.example.store`, entry point `src/main/java/com/example/store/StoreApplication.java`
- Dependencies: Spring Web MVC, Spring Data JPA, PostgreSQL driver
- Config: `src/main/resources/application.properties` — no datasource URL/credentials; they come from `compose.yaml` (see Infrastructure)

## Infrastructure (local dev)
- Containerized with **Docker Compose** (`compose.yaml` in repo root). Plan: add RabbitMQ, Elasticsearch and other services there as needed, one file for the whole stack.
- `spring-boot-docker-compose` (dev-only, optional) starts the compose services when the app runs and auto-configures connections (`lifecycle-management=start-only`: containers keep running after the app stops).
- Postgres 17: db/user/password `store`/`store`/`store` (throwaway dev values), port 5432, named volume `postgres-data`.
- Manual control: `docker compose up -d` / `docker compose down` (add `-v` to wipe data).
- Docker Desktop + WSL2 installed 2026-10-15. Docker CLI lives in `C:\Program Files\Docker\Docker\resources\bin` (may not be on PATH in older shells).
- Tests: compose support is skipped in tests; instead `TestcontainersConfiguration` (src/test) starts a throwaway `postgres:17` via `@ServiceConnection`. Integration tests add `@Import(TestcontainersConfiguration.class)`. Docker must be running for `mvnw test`.

## Repo & environment
- GitHub: https://github.com/mattrcc95/store (private), default branch `main`, remote `origin`
- Git identity (repo-local): `mattr` / mattrcc95@gmail.com
- OS: Windows 11. GitHub CLI installed at `C:\Program Files\GitHub CLI\gh.exe` (logged in as `mattrcc95`); may not be on PATH in older shells
- Don't commit secrets (DB passwords etc.) — use env vars or an ignored local properties file

## Conventions / preferences
- (add as they come up)

## Progress log
- 2026-10-15 — Initial commit of the generated Spring Boot project; created private GitHub repo and pushed `main`. Added this CLAUDE.md.
- 2026-10-15 — Chose Docker Compose for local infra. Installed Docker Desktop + WSL2; added `compose.yaml` (Postgres), `spring-boot-docker-compose` dependency, JPA settings. Project compiles.
- 2026-10-15 — After reboot: verified end-to-end — `mvnw spring-boot:run` starts the `store-postgres-1` container, Hikari connects (Postgres 17.11), app starts on :8080. Committed & pushed the DB setup.
- 2026-10-15 — Added Testcontainers (spring-boot-testcontainers + Testcontainers 2.x postgresql module); `contextLoads` passes against a container DB.

## Next steps
- Define what the store app should do (entities, endpoints)
