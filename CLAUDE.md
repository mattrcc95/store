# Store — project notes for Claude

This file is loaded automatically at the start of every Claude Code session in this folder.
**Claude: keep it current.** After any meaningful step (feature added, decision made, problem solved, next step changed), update the relevant sections below — especially *Progress log* and *Next steps*. Keep entries short.

## Project
- Spring Boot **4.1.1** app, Java **17**, Maven (use the wrapper: `./mvnw` / `mvnw.cmd`)
- Package: `com.example.store`, entry point `src/main/java/com/example/store/StoreApplication.java`
- Dependencies: Spring Web MVC, Spring Data JPA, PostgreSQL driver
- Config: `src/main/resources/application.properties` (only `spring.application.name=store` so far — no datasource configured yet, so the app/tests will fail to start until one is added)

## Repo & environment
- GitHub: https://github.com/mattrcc95/store (private), default branch `main`, remote `origin`
- Git identity (repo-local): `mattr` / mattrcc95@gmail.com
- OS: Windows 11. GitHub CLI installed at `C:\Program Files\GitHub CLI\gh.exe` (logged in as `mattrcc95`); may not be on PATH in older shells
- Don't commit secrets (DB passwords etc.) — use env vars or an ignored local properties file

## Conventions / preferences
- (add as they come up)

## Progress log
- 2026-10-15 — Initial commit of the generated Spring Boot project; created private GitHub repo and pushed `main`. Added this CLAUDE.md.

## Next steps
- Configure the PostgreSQL datasource
- Define what the store app should do (entities, endpoints)
