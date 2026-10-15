# Store

A multi-organization store. This first part covers **who can use the system and what they can do**:

- **Users and roles:**
  - one SUPER_ADMIN, who owns the store;
  - the ADMINs of each organization;
  - their REGULAR users.
- **Organizations** that group the users.
- **Login** with stateless JWT tokens.
- **Two browser apps** to use all of it.

| Folder | What it is | Runs on |
|---|---|---|
| [`backend/`](backend) | Spring Boot REST API + PostgreSQL. Users, organizations, login, every permission check. **Details: [backend/README.md](backend/README.md).** | http://localhost:8080 |
| [`frontend/client/`](frontend/client) | **Store client**, for ADMIN and REGULAR users | http://localhost:5173 |
| [`frontend/master-console/`](frontend/master-console) | **Master console**, for the SUPER_ADMIN only | http://localhost:5174 |
| [`frontend/shared/`](frontend/shared) | Code both apps share: API client, login session, UI components, styles | |

## Quick start

Prerequisites:
- JDK 17;
- Docker Desktop, running;
- Node.js 24 (with npm).

1. **Local settings.** Create `backend/src/main/resources/application-local.properties` with the JWT secret and the SUPER_ADMIN password. The file is git-ignored, and the template is in [backend/README.md](backend/README.md#running-locally).

2. **Start the three apps.** In IntelliJ, run **Store (all)**: it starts the three run configurations below together. Or use three terminals:

   ```bash
   # 1. backend: starts Postgres (Docker), migrates, creates the SUPER_ADMIN, seeds sample data
   cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local      # Windows: mvnw.cmd

   # 2. client (first time: npm install)
   cd frontend && npm install && npm run dev:client

   # 3. master console
   cd frontend && npm run dev:console
   ```

   | IntelliJ run configuration | Command |
   |---|---|
   | Backend (local) | `spring-boot:run -Dspring-boot.run.profiles=local` in `backend/` |
   | Frontend client (dev) | `npm run dev:client` in `frontend/` |
   | Frontend master console (dev) | `npm run dev:console` in `frontend/` |

3. **Log in.**

   | App | Account | Password |
   |---|---|---|
   | Master console (5174) | `m.ricci` (SUPER_ADMIN) | `store.super-admin.password` in your local settings |
   | Client (5173) | `olivia.bennett` (ADMIN of organization_1) | `store-dev-password` |
   | Client (5173) | `james.carter` (REGULAR of organization_1) | `store-dev-password` |

   The sample data has 5 organizations with 1 ADMIN and 3 REGULARs each. The full list is in [backend/README.md](backend/README.md#sample-data-local-profile-only).

To reset everything: run `docker compose down -v` in `backend/`, then start the backend again.

## The two apps

**Each app only lets in the roles it is meant for.** That's a convenience, not the security boundary: every permission is enforced by the backend, so the apps only offer what the backend would allow.

### Store client (ADMIN, REGULAR)

| | REGULAR | ADMIN |
|---|---|---|
| Own profile: view, edit name/surname/username/password | ✅ | ✅ |
| Users of own organization (REGULARs only): list, details | | ✅ |
| Add a REGULAR to own organization | | ✅ |
| Delete a REGULAR of own organization | | ✅ |

### Master console (SUPER_ADMIN)

- **Organizations:**
  - list with ADMIN/REGULAR counts;
  - create and rename;
  - delete. This also deletes all of the organization's users, and you confirm by typing its name.
- **Organization page:** its users, plus "add an ADMIN". An organization's last ADMIN can't be deleted; the console explains what to do instead.
- **All users:** every user, with a filter by organization. Details, and delete for anyone except yourself.
- **Own profile:** name, surname and password. The username `m.ricci` is fixed.

### Behaviour shared by both apps

- **Session:**
  - The access token lives in `sessionStorage`: it survives page reloads, not closing the tab.
  - The app logs out by itself when the token expires (1 hour). The header shows when that happens.
  - When the backend rejects the token (401: expired, password changed, user or organization deleted), the app goes back to login with an explanation.
- **Changing your password logs you out:** the backend revokes all your tokens.
- **Errors are shown exactly as the backend sends them:** a message banner, plus per-field messages. Forms do no validation of their own, so every rule in the UI is the backend's.

## Frontend technology

[Preact](https://preactjs.com) (React-like components, about 4 KB) and [Vite](https://vite.dev) (dev server and build), with no other dependencies.

- Plain JavaScript and JSX, hash-based routing (`#/users/…`) and about 200 lines of CSS.
- Each built app is around 10 KB gzipped.
- The apps call the backend directly at `http://localhost:8080`. Set `VITE_API_URL` to change it.
- The backend's CORS settings allow the two dev origins.

```
frontend/
├── package.json        scripts: dev:client, dev:console, build
├── vite.app.js         Vite setup shared by both apps (Preact JSX, ports, output)
├── shared/
│   ├── api.js          fetch wrapper, ProblemDetail errors, login/logout, token expiry
│   ├── hooks.js        session, hash routing, data loading, form submission
│   ├── ui.jsx          login, layout, profile, user list/detail, create-user form
│   └── style.css
├── client/             index.html, vite.config.js, src/main.jsx
└── master-console/     index.html, vite.config.js, src/main.jsx
```

`npm run build` writes the two static sites to `frontend/dist/client` and `frontend/dist/master-console`.

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs on pull requests into `main` and on pushes to `main`:

- **Backend:** build, then all tests (Testcontainers Postgres).
- **Frontend:** `npm ci` and the production build of both apps.
