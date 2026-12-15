# RBI Simplify

An open website that explains RBI rules in plain words. A visitor picks the kind of regulated entity they are, answers a few questions, and sees which Acts, Master Directions, circulars, amendments, notifications and drafts apply to them, what each one asks them to do, the deadlines, and the penalties RBI has imposed for not following them. Every document links to its page on rbi.org.in.

The first data pack covers NBFCs. Other entity types (banks, small finance banks, payments banks, co-operative banks and others) are already listed and show "not loaded yet" until their data pack is added.

## What is in it

| Part | Stack | Folder |
| --- | --- | --- |
| API | Java 21, Spring Boot 3.4, JPA, Flyway, Spring Security | `backend/` |
| Database | PostgreSQL 16 with full-text search | migrations in `backend/src/main/resources/db/migration` |
| Website | React 18, TypeScript, Vite, TanStack Query, React Router | `frontend/` |
| Deployment | Docker Compose, Nginx, optional Caddy for HTTPS, nightly backups | `deploy/` |

Screens: set up your profile, overview (stats, upcoming deadlines, what changed in the last week to year), documents, the reader (full text, plain summary, obligations, penalties, linked documents as a list or diagram, compare with the previous version), obligations, penalties, search, help, and an admin area.

The admin area (`/admin`) lets one or more editors add or change documents, write the rule for who a document applies to, and review new items that the RBI RSS feeds bring in every 6 hours.

## Deploy on a server

You need a Linux server with Docker and Docker Compose v2 (an AWS EC2 t3.small or bigger is enough).

```bash
git clone https://github.com/AdityaJakate/react-flow.git
cd react-flow/deploy
./deploy.sh
```

The first run creates `deploy/.env` with random database and admin passwords and prints the admin login. The site is then at `http://<server>/`, and the admin area at `/admin`. Run `./deploy.sh` again after a `git pull` to update.

### HTTPS

Point a domain at the server, then set these in `deploy/.env` and run `./deploy.sh` again:

```
HTTPS=true
DOMAIN=rbi.yourdomain.com
HTTP_PORT=8081
COOKIE_SECURE=true
```

Caddy gets and renews the certificate on its own. If you already run Nginx on the host, leave `HTTPS=false`, set `HTTP_PORT=8081`, and proxy your Nginx site to `http://127.0.0.1:8081`.

### Backups

The `backup` service writes a gzipped `pg_dump` to `deploy/backups/` once a day and keeps 14 days (`BACKUP_KEEP_DAYS`). To restore one:

```bash
cd deploy
./restore.sh backups/rbisimplify-20261215-0200.sql.gz
```

## Run it locally for development

```bash
# Database
docker run -d --name rbi-db -p 5432:5432 -e POSTGRES_DB=rbisimplify -e POSTGRES_USER=rbi -e POSTGRES_PASSWORD=rbi postgres:16-alpine

# API on :8080
cd backend
ADMIN_PASSWORD=dev-password mvn spring-boot:run

# Website on :5173, calling the API through the Vite proxy
cd frontend
npm install
npm run dev
```

Tests: `mvn test` in `backend/` and `npm test` in `frontend/`.

## Settings

All settings are environment variables, listed in `deploy/.env.example`.

| Variable | Default | What it does |
| --- | --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local database | Database connection |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | `admin`, none | First admin login, created on first start when a password is set |
| `SEED_ENABLED` | `true` | Loads the bundled data packs into an empty database |
| `INGEST_ENABLED`, `INGEST_CRON` | `true`, every 6 hours | Checks RBI's notification and press release RSS feeds |
| `COOKIE_SECURE` | `false` | Set `true` behind HTTPS |

## API

Public, no login:

- `GET /api/meta`: regulators and entity types with their question forms
- `GET /api/view?profile={json}`: every document marked as applying or not, with obligations, penalties and deadlines
- `GET /api/documents/{code}?profile={json}`: one document with chapters, versions, links, comparison, obligations and penalties
- `GET /api/search?q=`: full-text search across documents and paragraphs

Admin, behind a session login with CSRF protection: `/api/admin/documents`, `/api/admin/inbox`, `/api/admin/audit`. Every change is written to an audit log.

## Data and sources

The NBFC data pack (`backend/src/main/resources/seed/rbi-nbfc.json`) was built from RBI's own pages, and each document carries its rbi.org.in link. Summaries and obligations are plain-language readings of those pages, not legal advice; the RBI page is the authority.

RBI's full Master Directions catalogue is loaded by the database migration `V3__rbi_master_directions.sql`: 387 Master Directions from RBI's 32 listing pages (regulation and supervision directions for each entity type, plus subject directions such as FEMA, payments and currency). Each row has RBI's id, date, title, "updated as on" note, the RBI list it sits on and its rbi.org.in link. Rows on an entity type's list apply to that type; subject directions apply by activity, so they are shown but not marked as applying. Catalogue rows have no summaries or paragraphs; the NBFC data pack fills in the seven NBFC directions it covers. To refresh the catalogue, update `tools/rbi-catalogue/md/` and run `python3 tools/rbi-catalogue/build_md_migration.py <new migration file>` (see the script's header).

## Building on it

The project is set up to grow into a compliance tool. See [docs/EXTENDING.md](docs/EXTENDING.md) for adding entity types, regulators and data packs, swapping the applicability engine, and hooking compliance tasks onto new documents.
