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
| [`api/`](api) | The API contract both sides follow: OpenAPI 3.1 specs, one per area (auth, users, organizations, articles, sales) | |

## Quick start

Prerequisites:
- JDK 17;
- Docker Desktop, running;
- Node.js 24 (with npm).

1. **Local settings.** Create `backend/src/main/resources/application-local.properties` with the JWT secret and the SUPER_ADMIN username and password. The file is git-ignored, and the template is in [backend/README.md](backend/README.md#running-locally).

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
   | Master console (5174) | `super.admin` (SUPER_ADMIN) | `store.super-admin.password` in your local settings |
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
| Forgotten password of a REGULAR of own organization: create a one-time reset link (3 hours) to hand over | | ✅ |
| Set a new password from a reset link (`#/reset-password/<token>`, no login needed) | ✅ | ✅ |
| Articles: the common catalog plus the organization's own articles, loaded 20 at a time while scrolling, with the total, euro prices and stock (common articles: unlimited). A click on a row opens the article. | ✅ | ✅ |
| Create an article of own organization ("Create article": description, price, stock starting at 0; the code `A-000001`, … is generated). Fields left empty or invalid turn red when submitting and nothing is sent. | | ✅ |
| Edit an own article (description, price, stock; "Edit" in the article modal) or delete one never sold (red trash can, then "Yes" in the confirmation bar at the bottom). Common articles are read-only. | | ✅ |
| Article search: type a name or code, the list filters once typing pauses (250 ms) | ✅ | ✅ |
| New sale: start one, add articles from a search dropdown (more matches load while scrolling inside it), choose the quantity in a modal with a live line total, edit or remove lines, then confirm closing. Sold-out articles are not offered, and a line can't take more pieces than the stock left (minus the other lines of the article); the backend checks again when closing. More than 20 pieces of an article are split over lines of at most 20. The sale in progress survives a page reload (`sessionStorage`, per user). | ✅ | ✅ |
| Sale journal: the organization's sales, newest first, 20 at a time while scrolling (date, seller, lines, total). A click opens the sale with its lines and their price at sale time; a click on a line shows its article with the current sale price. | ✅ | ✅ |

### Master console (SUPER_ADMIN)

- **Organizations:**
  - list with ADMIN/REGULAR counts;
  - create and rename;
  - no delete: organizations are removed only manually in the database (see `backend/README.md`, "Purging an organization").
- **Organization page:** its users, plus "add an ADMIN". An organization's last ADMIN can't be deleted; the console explains that another ADMIN has to be added first.
- **All users:** every user, with a filter by organization. Details, and delete for anyone except yourself.
- **Forgotten passwords:** on any user page except your own, "Create password reset link" gives a one-time link (valid 3 hours) that opens in the store client (`VITE_CLIENT_URL`). Hand it over privately. You never see the new password.
- **Own profile:** name, surname and password. The username (`super.admin` locally) is fixed.

### Behaviour shared by both apps

- **Session:**
  - The access token lives in `sessionStorage`: it survives page reloads, not closing the tab.
  - The token holds only the user id and its validity, no role or profile. Right after login the app asks `GET /users/me` for the role, to refuse the wrong app, before the session starts.
  - The app logs out by itself when the token expires (1 hour). The header shows when that happens.
  - When the backend rejects the token (401: expired, password changed, user or organization deleted), the app goes back to login with an explanation.
- **Changing your password logs you out:** the backend revokes all your tokens.
- **Too many failed logins** (5 for one username from one place, or 30 from one place) block further attempts for 15 minutes. The login page shows the backend's message with the wait.
- **Errors are shown exactly as the backend sends them:** a message banner, plus per-field messages. Forms do no validation of their own, so every rule in the UI is the backend's. One exception: the new-sale quantity modal accepts only whole numbers ≥ 1, since it computes the line total and the split into lines of 20 locally.
- **Every password field** (login, creating a user, changing your own password) has the usual **eye icon** inside it: click it to see what you typed, click again to hide it.
- The client never displays technical user ids (not even on your own profile). It still uses them in its URLs and requests. The master console shows them.

## Frontend technology

[Preact](https://preactjs.com) (React-like components, about 4 KB) and [Vite](https://vite.dev) (dev server and build), with no other dependencies.

- Plain JavaScript and JSX, hash-based routing (`#/users/…`) and about 200 lines of CSS.
- Each built app is around 10 KB gzipped.
- The apps call the backend directly at `VITE_API_URL`. The master console also needs `VITE_CLIENT_URL`, the store client's address, which its password reset links point to. The dev servers default to `http://localhost:8080` and `http://localhost:5173`. **`npm run build` fails without them**, because a build would otherwise point at the visitor's own machine. Build locally with `VITE_API_URL=http://localhost:8080 VITE_CLIENT_URL=http://localhost:5173 npm run build`.
- The backend's CORS settings allow the two dev origins.

```
frontend/
├── package.json        scripts: dev:client, dev:console, build, test
├── vite.app.js         Vite setup shared by both apps (Preact JSX, ports, output)
├── vitest.config.js    test setup (happy-dom, same JSX setup)
├── shared/
│   ├── api.js          fetch wrapper, ProblemDetail errors, login/logout, token expiry
│   ├── hooks.js        session, hash routing, data loading, form submission
│   ├── ui.jsx          login, layout, profile, user list/detail, create-user form
│   ├── style.css
│   └── *.test.js(x)    tests of the API client/session and the shared components
├── client/             index.html, vite.config.js, src/main.jsx, src/App.jsx (routes, users), src/articles.jsx (catalog,
│                       article modal, create/edit/delete),
│                       src/sales.jsx (new sale, sale journal), src/lists.js (chunked lists, search pause)
│                       and their tests
├── master-console/     same structure
└── test/               test helpers (fake backend, fake JWT, render/type/click) and per-test cleanup
```

`npm run build` writes the two static sites to `frontend/dist/client` and `frontend/dist/master-console`.

### Frontend tests

`npm test` runs [Vitest](https://vitest.dev) in a simulated browser ([happy-dom](https://github.com/capricorn86/happy-dom)) with a **fake backend**, so no server is needed. Components are rendered with Preact's own `preact/test-utils`. The tests cover:

- **API client and session:** ProblemDetail errors, unreachable backend, refusing the wrong role at login, logout on 401 and when the token expires.
- **Shared components:** only changed profile fields are sent, mismatched passwords are caught, backend field errors are shown, a password change logs out, the SUPER_ADMIN username is locked, the last-ADMIN explanation.
- **Each app's role-based screens:**
  - REGULAR sees the sales tabs, the articles and the profile, ADMIN also the users of their organization, and each app refuses the other roles;
  - the articles load chunk by chunk while scrolling (with a fake `IntersectionObserver`, which happy-dom lacks), stop at the last chunk and on an error;
  - the article search sends one request per typing pause (not per letter), scrolls its matches, and drops a late answer to an older search;
  - articles: stock column, "Create article" for ADMINs only, the form's checks (red only after submitting, cleared when edited, nothing sent while invalid, backend messages on their field), the read-only article modal for REGULARs and common articles, editing, deleting only after "Yes" in the bottom bar, a refused (sold) delete;
  - new sale: splitting quantities over lines of at most 20; the dropdown asks for in-stock articles only and scrolls its matches; a line can't exceed the stock left; the live line total; editing and removing lines; the sale survives a reload; closing sends only articles and quantities, then starts an empty sale; backend errors are shown on their line; discarding;
  - sale journal: chunks while scrolling, no ids shown, the sale modal with price at sale time and, per line, the article's current sale price;
  - organization counts, create, ADMIN creation, delete only after typing the name, user filter, no self-delete.

`main.jsx` only renders `App.jsx` into the page, so the tests can import `App` without starting the app.

## CI

GitHub Actions (`.github/workflows/ci.yml`) runs on pull requests into `main`, on pushes to `main` and on pushed `v*` tags (releases). A first job, **Detect changes**, decides what to run. Then two independent chains run in parallel, and each test job starts as soon as its own build has passed:

```
                ┌──▶ Backend build  ──▶  Backend test    (only if backend/ changed)
Detect changes ─┤
                └──▶ Frontend build ──▶  Frontend test   (only if frontend/ changed)
```

| Changed files | Runs |
|---|---|
| `backend/**` | backend chain: `./mvnw package -DskipTests`, then `./mvnw test` (Testcontainers Postgres) |
| `frontend/**` | frontend chain: `npm ci` + `npm run build`, then `npm test` |
| `.github/workflows/**` | both chains |
| only docs, `.run/`, `CLAUDE.md`, … | nothing |
| manual run, or unknown base commit (new branch, force push) | both chains |
| `v*` tag | both chains, then **Deploy to Render** (see below) |

A chain that isn't needed shows as **skipped**. That also counts as passing if these checks are ever made required for merging.

Pushes and merges to `main` **never deploy**. A release is a `v*` tag pushed for a commit of `main`:

```
Detect changes + tag check ──▶ both chains (build ──▶ test) ──▶ Deploy to Render
```

1. **Tag check** (in *Detect changes*): the tagged commit must be on `main`, otherwise the run stops before any build.
2. Both chains build and test that commit, whatever changed.
3. **Deploy to Render**, only if everything passed: it tells the backend and both frontends to deploy **exactly the tagged commit**, even if `main` has moved on since. All three secrets `RENDER_DEPLOY_HOOK_*` must exist, or the release fails without deploying anything. Two releases never deploy at the same time: the second waits for the first.

See [Deployment](#deployment) for how to release and roll back.

## Deployment

The hosted environment runs the latest **release**: a `v*` tag on `main` whose build and tests pass (see [CI](#ci)). Merging into `main` alone deploys nothing. The database stays between deploys, and Flyway applies new migrations to it when the new backend starts. If a migration fails, the new backend doesn't start and the previous one keeps serving.

| Part | Where | Notes |
|---|---|---|
| Database | [Neon](https://neon.com) free Postgres, region Frankfurt | Permanent, 1 GB. Sleeps after 5 idle minutes and wakes on the next connection. |
| Backend | [Render](https://render.com) free web service, [`backend/Dockerfile`](backend/Dockerfile) | 512 MB. **Sleeps after 15 idle minutes**: the first request after that takes about a minute. |
| Client, master console | Render static sites | Always on, HTTPS. Strict security headers (CSP: own scripts/styles only, API as the only other origin; no framing). |

Everything is declared in [`render.yaml`](render.yaml) (a Render Blueprint) except secrets, which are typed into Render or generated by it. Render's auto-deploy is off: only CI's deploy job (see [CI](#ci)), through each service's **deploy hook**, puts a new version live. Backend settings and their env vars: [backend/README.md, Configuration](backend/README.md#configuration).

> **Migrations are permanent once deployed.** After the hosted database has applied a `V<n>` script, that script must never be edited, squashed, renamed or deleted: every database change is a new migration.

### Releasing

From an up-to-date `main` (versions like `v0.1.0`, `v0.2.0`, …):

```bash
git switch main && git pull
git tag -a v0.1.0 -m "v0.1.0"
git push origin v0.1.0
```

Or in the GitHub web UI, which creates tags through releases:

1. *Releases → Draft a new release*.
2. *Choose a tag*: type a new name starting with `v` (e.g. `v0.1.0`), then *Create new tag on publish*.
3. *Target*: leave `main` (the default).
4. **Publish release**: the tag is created now, and that starts the release run.

Watch out:

- **Save draft doesn't deploy.** A draft release creates no tag, so nothing runs until it is published.
- **The target must be `main`.** Another branch, or a commit that isn't on `main`, is refused by the tag check, and nothing is deployed.
- **The name must start with `v`.** Other tags (e.g. `release-1`) start no run.

Publishing also sends a "release published" event, which the workflow doesn't listen to: one release, one run.

Either way, follow the run in the **Actions** tab; its summary lists what was deployed.

- **The release changes `render.yaml`** (new env var, header, …): sync the Blueprint in Render (*Blueprints → store → Manual Sync*) **before** pushing the tag. A deploy only reads the settings Render already has. For example, a console build without `VITE_CLIENT_URL` fails on purpose, and Render then keeps the previous version.
- **A release failed** (tests, tag check, missing secret): nothing was deployed. Fix it on `main` and tag a new version. Don't move or reuse a tag.
- **Roll back:** in *Actions*, open the run of an earlier tag and choose *Re-run all jobs*: it deploys that tag's commit again (GitHub allows re-runs for 30 days; for an older release, revert on `main` and tag a new version). A rollback doesn't undo migrations: the older backend has to work with the newer schema, or startup fails (`ddl-auto=validate`) and Render keeps the current version.

### First-time setup

1. **Neon:** sign up (GitHub login), create project `store` in **AWS Europe Central (Frankfurt)**, Postgres 17. From *Connect*, take the **direct** (not pooled) connection details. The JDBC URL is
   `jdbc:postgresql://<host>/<database>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`
   (full certificate check against the JVM's trusted CAs); user and password go into their own variables, not into the URL.
2. **Render:** sign up (GitHub login, grant access to this repository only), then *New → Blueprint*, pick this repository. Render reads `render.yaml` and asks for the `sync: false` values: the three datasource values from step 1 and the SUPER_ADMIN username (not `super.admin`), a long random password, name and surname.
3. Check that the three URLs Render assigns are `https://<service name>.onrender.com`. If one differs, update `connect-src`, `VITE_API_URL` and `STORE_CORS_ALLOWED_ORIGINS` in `render.yaml`.
4. **Articles:** run [`deploy/articles.sql`](deploy/articles.sql) once against Neon (same 200 articles as the local seeder; running it again changes nothing): `psql "<Neon connection string>" -f deploy/articles.sql`, or paste it into Neon's SQL editor.
5. **Deploy hooks:** for each Render service, *Settings → Deploy Hook*: copy the URL into the GitHub repository secret `RENDER_DEPLOY_HOOK_BACKEND`, `RENDER_DEPLOY_HOOK_CLIENT` or `RENDER_DEPLOY_HOOK_CONSOLE`. 
6. **First release:** tag `main` (see [Releasing](#releasing)).
7. Log in to the master console, then create organizations and users. Seeders don't run outside the `local` profile, so the hosted database starts with the SUPER_ADMIN only.
