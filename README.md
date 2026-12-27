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

## Dev mode

Dev mode runs the database, the API and the website on your machine, and picks up code changes as you save. It needs only Docker with Docker Compose 2.24 or later (`docker compose version`): no Java, Maven or Node on your machine.

```bash
./dev.sh
```

| What | Where | Runs in |
| --- | --- | --- |
| Website | http://localhost:5173 | Vite dev server (`node:22`), website changes show at once |
| Admin | http://localhost:5173/admin, sign in as `admin` / `dev` | |
| API | http://localhost:8080 | Spring Boot with devtools (`maven:3.9-eclipse-temurin-21`), restarts by itself when Java changes |
| Database | `localhost:5432`, database `rbisimplify`, user `rbi`, password `rbi` | `postgres:16-alpine` |

The first start downloads packages and takes a few minutes; later starts take seconds. Set `DEV_DB_PORT`, `DEV_API_PORT` or `DEV_WEB_PORT` to use other ports. The ports are open on this machine only (127.0.0.1), not to your network.

How it differs from production:

- The API runs with the `dev` profile (`backend/src/main/resources/application-dev.yml`).
- Every schedule is off, so nothing calls RBI's site or spends AI credits by itself.
- The admin login is `admin` / `dev` unless `dev.env` sets `ADMIN_PASSWORD`, and the bundled data packs are loaded into the empty database.
- Data lives in a Docker volume, separate from production. Build output and packages stay in volumes too, so `backend/target` and `frontend/node_modules` on your machine are left alone.

| Command | What it does |
| --- | --- |
| `./dev.sh` | Start, wait until ready, then follow the logs. Ctrl+C stops following; the stack keeps running |
| `./dev.sh stop` | Stop everything, data kept |
| `./dev.sh reset` | Start again with an empty database |

To try a job, open Admin > Scheduled jobs and press Run now. Reading RBI's feeds and pages calls rbi.org.in. The AI job shows "Can't run here" until an AI key is set: put it in a `dev.env` file at the repo root (kept out of git), for example `ANTHROPIC_API_KEY=...`, and run `./dev.sh` again. A change to `backend/pom.xml` restarts the API container, which loads the new packages.

### Without Docker

```bash
# Database
docker run -d --name rbi-db -p 5432:5432 -e POSTGRES_DB=rbisimplify -e POSTGRES_USER=rbi -e POSTGRES_PASSWORD=rbi postgres:16-alpine

# API on :8080, with schedules off and admin / dev
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# Website on :5173, calling the API through the Vite proxy (API_TARGET, default http://localhost:8080)
cd frontend
npm install
npm run dev
```

### Tests

`mvn test` in `backend/` (tests that need PostgreSQL start one in Docker, and are skipped when Docker isn't running) and `npm test` in `frontend/`.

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

## Settings

All settings are environment variables, listed in `deploy/.env.example`.

| Variable | Default | What it does |
| --- | --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | local database | Database connection |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | `admin`, none | First admin login, created on first start when a password is set |
| `SEED_ENABLED` | `true` | Loads the bundled data packs into an empty database |
| `INGEST_ENABLED`, `INGEST_CRON` | `true`, every 6 hours | Checks RBI's notification and press release RSS feeds |
| `RBI_IMPORT_ENABLED`, `RBI_IMPORT_CRON` | `true`, 01:30 IST nightly | Reads the full text of RBI documents from rbi.org.in and finds new notifications |
| `RBI_IMPORT_DELAY_MS` | `3000` | Wait between RBI pages, to be polite to RBI's site |
| `RBI_NOTIFICATIONS_FROM_ID` | `12600` | First RBI notification id to look at (about January 2024) |
| `COOKIE_SECURE` | `false` | Set `true` behind HTTPS |
| `ANTHROPIC_API_KEY` | none | Claude API key for AI summaries |
| `OPENAI_API_KEY`, `GEMINI_API_KEY`, `DEEPSEEK_API_KEY`, `QWEN_API_KEY` | none | Keys for ChatGPT, Gemini, DeepSeek or Qwen. Set one key, and the matching AI is used. With no key at all, the AI step is off |
| `OPENAI_MODEL`, `GEMINI_MODEL`, `DEEPSEEK_MODEL`, `QWEN_MODEL` | `gpt-6.3-astra`, `gemini-3.8-flash`, `deepseek-flash`, `qwen3.8-max` | Model used for each provider. Each also has a `_BASE_URL` setting; Qwen's default address is Singapore's |
| `CUSTOM_AI_API_KEY`, `CUSTOM_AI_BASE_URL`, `CUSTOM_AI_MODEL` | none | Any other service with an OpenAI-style API, such as Kimi, GLM or a model you host. All three are needed |
| `AI_PROVIDER` | none | `claude`, `openai`, `gemini`, `deepseek`, `qwen` or `custom`. Without it, the first provider with a key is used, in that order |
| `AI_SIMPLIFY_ENABLED`, `AI_SIMPLIFY_CRON` | `true`, 03:30 IST nightly | Runs the AI step after the text import |
| `AI_MODEL`, `AI_EFFORT` | `claude-opus-5-5`, `medium` | Claude model and effort level used. Claude only |
| `AI_MAX_DOCS` | `100` | Most documents simplified in one run, to cap spend |
| `AI_DUTY_PASS_MAX_DOCS` | `50` | Most documents the "Fill in due dates and duty types with AI" job sends in one run (by hand only) |
| `AI_MAX_INPUT_CHARS` | `1200000` | Documents longer than this are marked Too long and skipped |
| `PUBLIC_BASE_URL` | none | This site's address (`https://rbi.example.com`), for links in emails and calendar files. Without it calendar events link to RBI's page and the weekly email is off |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_STARTTLS` | none, `587`, none, none, `true` | SMTP server for the weekly email. Without `MAIL_HOST` no mail is ever sent |
| `MAIL_FROM` | none | Sender address of the weekly email |
| `DIGEST_ENABLED`, `DIGEST_CRON` | `false`, Mondays 08:00 IST | Weekly email on or off, and when it runs (Spring cron, India time). It needs `MAIL_HOST`, `MAIL_FROM` and `PUBLIC_BASE_URL` too, and sends nothing while the register's trust checks are unmet (Admin shows why) |

## API

Public, no login:

- `GET /api/meta`: regulators and entity types with their question forms
- `GET /api/view?profile={json}`: every document marked as applying or not, with obligations, penalties and deadlines
- `GET /api/documents/{code}?profile={json}`: one document with chapters, versions, links, comparison, obligations and penalties
- `GET /api/search?q=`: full-text search across documents and paragraphs
- `GET /api/export/register.csv?profile={json}&scope=mine|all&includeUncheckedAi=false`: the register as CSV for Excel (UTF-8 with BOM); duties written by AI that no one has checked are left out unless asked for; the last rows say whether the register's checks are met
- `GET /api/export/calendar.ics?…`: the same register's dates (fixed due dates, rules taking effect, documents in force later) as an iCalendar file
- `GET /api/digest` (whether the weekly email is on here, and the register's trust checks), `POST /api/digest/subscribe`, `POST /api/digest/confirm?token=`, `POST /api/digest/unsubscribe?token=`: the weekly email, with double opt-in and one-click stop (`List-Unsubscribe` with `List-Unsubscribe-Post`). Emails link to the site's `/digest/confirm` and `/digest/stop` pages, which change nothing until the reader presses the button, so mail scanners that open links can't confirm or stop a sign-up; `GET /api/digest/confirm` and `GET /api/digest/unsubscribe` only redirect to those pages. Only the address and the setup answers are kept; sign-ups never confirmed are deleted after 7 days and stopped ones at the next weekly run
- `GET /api/review-coverage`: per entity type, how many live duties an editor has checked, and the editor's target
- `POST /api/reports`: "Report an error" on a duty (message, optional contact). Nginx limits it and the weekly email sign-up to a few a minute per visitor, and the confirm and stop buttons to 30 a minute
- `POST /api/activity`: adds one to today's total for a document open, a reader tab or a click through to RBI's page. Only daily totals are kept, nothing about the visitor; clicks by signed-in editors aren't counted. Nginx limits it to a short burst per visitor

Admin, behind a session login with CSRF protection: `/api/admin/documents`, `/api/admin/inbox`, `/api/admin/audit`, and `GET`/`POST /api/admin/import/rbi` (status of the RBI text import, and start a run now), `GET`/`POST /api/admin/ai/simplify` (status of the AI step, and start a run now), `GET /api/admin/activity?days=7` (how many people opened each document, and which reader tabs they used, over 1 to 365 days), `GET /api/admin/digest` (weekly email state, counts and last run), `GET /api/admin/review/queue` (unchecked duties with RBI's paragraph text), `PUT /api/admin/obligations/{code}/applicability`, `PUT /api/admin/review-targets/{type}` and `/api/admin/reports`. Every change is written to an audit log.

Scheduled jobs, for editors:

- `GET /api/admin/jobs`: every background job (`rss-ingest`, `rbi-import`, `ai-simplify`, `ai-duty-pass`) with its schedule in words, the next run when its schedule is on, whether it can run on this server, and its last 10 runs since the server started. `scheduledRunsOn` is false when no schedule is on, as in dev mode
- `POST /api/admin/jobs/{id}/run`: starts a run in the background and answers 202 with the job. 409 when it is already running or can't run on this server (the message says which), 404 for an unknown id. Each run by hand is written to the audit log

The inbox's refresh and the RBI import and AI buttons share the same runs, so a job never runs twice at once.

## Data and sources

The NBFC data pack (`backend/src/main/resources/seed/rbi-nbfc.json`) was built from RBI's own pages, and each document carries its rbi.org.in link. Summaries and obligations are plain-language readings of those pages, not legal advice; the RBI page is the authority.

RBI's full Master Directions catalogue is loaded by the database migration `V3__rbi_master_directions.sql`: 387 Master Directions from RBI's 32 listing pages (regulation and supervision directions for each entity type, plus subject directions such as FEMA, payments and currency). Each row has RBI's id, date, title, "updated as on" note, the RBI list it sits on and its rbi.org.in link. Rows on an entity type's list apply to that type; subject directions apply by activity, so they are shown but not marked as applying. Rows start without paragraphs; the full-text import below fills them in, and the NBFC data pack's seven edited directions are kept as they are. To refresh the catalogue, update `tools/rbi-catalogue/md/` and run `python3 tools/rbi-catalogue/build_md_migration.py <new migration file>` (see the script's header).

RBI's master circulars are loaded by `V5__rbi_master_circulars.sql`: 70 master circulars from RBI's list (2022 onward), with each year's circular linked to the next as a version. Circulars whose title names UCBs apply to UCBs; the rest wait until their text is read. To refresh, update `tools/rbi-catalogue/mc.txt` and run `python3 tools/rbi-catalogue/build_mc_migration.py <new migration file>`.

### Full text, paragraphs and summaries

`RbiImportService` runs on the server, a minute after start and then nightly (`RBI_IMPORT_CRON`), or from the admin page's "Read now" button. It:

1. Opens each RBI document's own page on rbi.org.in, one page every `RBI_IMPORT_DELAY_MS`, and stores its chapters and numbered paragraphs, its ref no, date and addressee. Documents an editor has already written up are not touched.
2. Writes a summary from RBI's own sentences: who it covers, when it starts, and what it covers (the chapter names, or the paragraphs an amendment changes). These are extracts, marked as such in the reader, not plain-language rewrites.
3. Where a document's coverage was still unknown, reads it from the text ("applicable to all Commercial Banks …") and records the sentence it used. An amendment that changes one Master Direction takes that direction's coverage, and says so.
4. Links each document to the RBI documents its text points to ("Changes", "Refers to").
5. Walks RBI's notification pages by id from `RBI_NOTIFICATIONS_FROM_ID`, adds each new notification with its text, and remembers where it stopped.

Progress is in the `text_status` column and on the admin page. A page that fails is tried again on the next run.

### AI summaries, obligations and penalties

`AiSimplifyService` sends each document whose text has been read to the AI provider in use, once, and stores what comes back. It runs nightly at `AI_SIMPLIFY_CRON` or from the admin page's "Simplify now" button, and only when a provider's key is set: Claude, ChatGPT, Gemini, DeepSeek, Qwen, or another OpenAI-style service (see Settings). The admin page shows which provider and model are in use, or why the step is off. Every provider gets the same prompt and the same checks. Keys stay on the server in `deploy/.env`; they never appear in the website, the API's replies or the logs. For every Master Direction, master circular, amendment and notification it writes:

- a plain-language summary of three to six sentences, which replaces the extract summary;
- for an amendment or notification, what it changes;
- the obligations it creates, each with a due date where the text gives one and a priority;
- what the text says happens on non-compliance. Penalties are listed only where RBI's text states them.

Every obligation and penalty must cite the numbered RBI paragraph it comes from. Anything that cites a paragraph the document doesn't have is dropped. The reader marks this text as written by AI and shows RBI's own wording of each cited paragraph beside it. Documents an editor has written up are left alone, and AI obligations are stored apart from editor ones (`obligation.source = 'ai'`), so a re-run replaces only its own.

Cost: each document is one API call, billed to the account the key belongs to (for Claude, the Claude Console account). Long Master Directions cost more than short notifications. `AI_MAX_DOCS` limits how many are done per night, so the first full pass is spread over several nights. Token counts for the last run are on the admin page. Get a Claude key at platform.claude.com. Progress is in the `ai_status` column (`Done`, `Declined`, `Skipped`, `Too long`, `Failed`); failed documents are tried again on the next run.

### Due dates and duty types with AI (run by hand)

Many AI duties have no due wording the rules can read (they are "Undated") or could only be sorted as "process". The admin Jobs page's "Fill in due dates and duty types with AI" job (`ai-duty-pass`, in `AiDutyPassService`) asks the AI provider in use about them. It has no schedule: it runs only when you press Run now, and each run spends API credits. One request per document holds the duties and the RBI paragraphs they cite, and asks for the due wording copied word for word, plus the duty type and functions from the fixed lists. What it keeps:

- a due wording only when it is found in the cited paragraphs (spacing, quote marks and letter case aside); the due rules (`DueRuleParser`) then decide what kind of due it is, never the AI. A wording not in the text is dropped and counted;
- a duty type and functions only when every value is one of the known ones (`classified_by = 'ai'`);
- nothing on duties an editor reviewed or sorted.

Each change is a `changed` row in the register's change log (actor `ai-duty-pass`); review state is left as it is. Every duty asked about gets `due_ai_checked_at`, so the next run carries on with the rest and never pays twice for one duty. Duties whose cited paragraphs aren't stored yet are not sent and wait for RBI's text. `AI_DUTY_PASS_MAX_DOCS` caps the documents per run; a run stops after 5 failures in a row. The run's summary on the Jobs page gives documents done, duties dated and sorted, wordings not found in the text, documents waiting for text, and tokens in and out.

### Summaries written in advance (no API key needed)

`V7__ai_summaries_nbfc.sql`, `V8__ai_summaries_banks.sql`, `V9__ai_summaries_sfb.sql`, `V10__ai_summaries_ucb.sql`, `V11__ai_summaries_lab.sql` `V12__ai_summaries_rcb.sql`, `V13__ai_summaries_pb.sql`, `V14__ai_summaries_rrb.sql`, `V15__ai_summaries_mc.sql`, `V16__ai_summaries_institutions.sql` and `V17__ai_summaries_cross_sector.sql` add plain-language summaries, obligations and penalties for 450 documents that have no editor write-up: 37 for NBFCs (V7), 47 for commercial banks (V8), 41 for small finance banks (V9), 36 for urban co-operative banks (V10), 33 for local area banks (V11), 29 for rural co-operative banks (V12), 28 for payments banks (V13), 26 for regional rural banks (V14), 70 master circulars (V15), 39 directions for all India financial institutions, ARCs, credit information companies and single sectors (V16) and 64 directions that apply across sectors (V17). `V18__ai_summaries_nbfc_editor.sql` covers the 7 NBFC directions an editor already summarised: it keeps the editor's summary and obligations and adds AI obligations, penalty notes and what changed (their JSON files carry `"keepSummary": true`). V8 also carries corrected quotes for 22 of the NBFC directions. Claude wrote them in advance from each direction's text on rbi.org.in, and every obligation and penalty cites RBI's paragraph numbers and quotes RBI's own words. They are stored exactly like the AI step's output (`summary_kind = 'ai'`, `ai_status = 'Done'`, `obligation.source = 'ai'`), so the reader marks them as AI text and the nightly AI step skips them. Directions an editor wrote up are left alone, and applying a document again replaces its AI obligations, so a later migration can safely correct an earlier one.

The source files are `tools/ai-summaries/md-<RBI id>.json` for Master Directions, `mc-<RBI id>.json` for master circulars and `nt-<RBI id>.json` for notifications and amendments, one per document. To change one or add a batch, edit or add files there and build a new migration:

```
python3 tools/ai-summaries/build_ai_migration.py <new migration file> [code-prefix-glob | @codes.txt]
```

Pass a glob such as `md-129*` or a file listing one code per line (`@tools/ai-summaries/v8-codes.txt`, `v9-codes.txt`, `v10-codes.txt`, `v11-codes.txt`, `v12-codes.txt`, `v13-codes.txt`, `v14-codes.txt`, `v15-codes.txt`, `v16-codes.txt`, `v17-codes.txt`, `v18-codes.txt`, `v20-codes.txt`, `v21-codes.txt`, `v22-codes.txt`, `v23-codes.txt`, `v24-codes.txt`, `v25-codes.txt`, `v26-codes.txt`, `v27-codes.txt`, `v28-codes.txt`, `v29-codes.txt`, `v30-codes.txt`, `v31-codes.txt`, `v32-codes.txt`, `v33-codes.txt` and `v34-codes.txt` are the V8 to V18 and V20 to V34 lists). V19 adds the 492 notifications RBI issued from November 28, 2025, linked to the directions they change, V20 adds plain-language write-ups for the first 36 of them, V21 adds 30 more, covering the rest of the December 2025 notices, V22 adds 38 more, covering the January 2026 notices, V23 adds 12 more, covering the February 2026 notices, V24 adds 41 more, covering the March 2026 notices, V25 adds 76 more, covering the April 2026 notices, and V26 adds 19 more, covering the May 2026 notices, and V27 adds 81 more, covering the June 2026 notices, and V28 adds 45 more, covering the July 2026 notices, and V29 adds 25 more, covering the August 2026 notices, and V30 adds 22 more, covering the September 2026 notices, and V31 adds 31 more, covering the October 2026 notices, and V32 adds 16 more, covering the November 2026 notices, and V33 adds 20 more, covering the December 2026 notices. Together they cover all 492 notifications RBI issued from November 28, 2025 to December 15, 2026. V34 adds the 12 issued from December 16 to 22, 2026, with their catalogue rows (`tools/notifications/build_v34.py`) and summaries in one migration. Never edit a migration that has already run; put corrections in a new one.

## Building on it

The project is set up to grow into a compliance tool. See [docs/EXTENDING.md](docs/EXTENDING.md) for adding entity types, regulators and data packs, swapping the applicability engine, and hooking compliance tasks onto new documents.
