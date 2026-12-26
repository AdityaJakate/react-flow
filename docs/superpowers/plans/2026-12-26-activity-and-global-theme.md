# Click Summary and Global Theme Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Editors can see how many people opened each RBI document, and every screen takes its look from one theme file.

**Architecture:** The website tells the API when a document, a tab or RBI's page is opened. The API only adds to daily totals in a new `activity_count` table, and editors see the totals at `/admin/activity`. All colours, fonts and sizes move to `theme.css`; `app.css` only uses those names.

**Tech Stack:** Java 21, Spring Boot 3.4.1, PostgreSQL 16, Flyway, React 18, TypeScript, Vite, TanStack Query, Vitest. All already in the project.

**Spec:** the next section of this file. Written against commit `32a83f0` of `AdityaJakate/react-flow`.

## Spec

1. The admin area shows a summary of what was clicked, such as "100 people opened this circular". It does not show who.
2. For each document: people, opens, and clicks through to RBI's website. Also how often each reader tab was used.
3. No visitor data is stored: no name, ID, IP address, entity type or time of a single click. Only totals per day.
4. One person is counted once per document per day, on one browser. The screen says so.
5. Clicks by signed-in editors are not counted, so they don't distort the numbers.
6. One global theme, light and dark, using the look of the approved screenshots.
7. Simple code, reused components, and a written reason for each significant choice.

**Not included:** moving to React 17 or eqomply's folder tree. See decision 0001 in Task 1.

## Global Constraints

- Keep the current stack and versions. New packages allowed: `@fontsource-variable/inter`, `@fontsource-variable/space-grotesk` (website), and Testcontainers in test scope (API).
- Keep the current structure: backend packages by feature under `com.eqomply.rbisimplify`, website code in `features/`, `pages/` and `components/ui/`.
- If simple code does the job, use it. Reuse `components/ui` before writing a new component.
- Never edit a migration that has already run. This plan uses `V35`; if that number is taken, use the next free one.
- Do not change any RBI title, reference number, paragraph, date, amount or link.
- Colours, shadows and fonts appear only in `theme.css`.
- A failed counting call must never break, delay or show an error on a page.
- A "day" is a day in Asia/Kolkata, in the browser and in the database.
- Comments say why, not what. Significant choices get a record in `docs/decisions/`.
- Work on branch `feature/activity-and-theme`.

**Roles, if run with subagents:** the main session is scrum master (assigns tasks, settles disagreements, reports). React developer: Tasks 1, 3, 4. Java developer: Task 2. Each task is reviewed by a fresh reviewer for that language, never by its author.

## Review Focus

1. One person reloads a document five times: 5 opens, 1 person. *(Tasks 2 and 3)*
2. Browser storage is blocked, or the API is down: the page works normally with no error. *(Task 3)*
3. Two people open the same document at the same moment: both are counted. *(Task 2)*
4. A document is deleted after people opened it: its totals still show, using the document code as the title. *(Task 2)*
5. Someone sends thousands of made-up clicks: they are refused after a short burst, and unknown document codes are never counted. *(Task 2)*

## File Structure

| File | Responsibility |
|---|---|
| `frontend/src/styles/theme.css` | New. Every colour, font, shadow and size, light and dark |
| `frontend/src/styles/app.css` | Changed. Layout and components, using theme names only |
| `frontend/public/theme-init.js` | New. Applies the saved theme before the page draws |
| `backend/.../activity/` | New package. Add to totals and report them |
| `frontend/nginx.conf` | Changed. Rate limit for the counting endpoint |
| `frontend/src/features/activity/activity.ts` | New. Sends clicks and remembers what this browser opened today |
| `frontend/src/pages/admin/AdminActivityPage.tsx` | New. The editors' summary |
| `docs/decisions/` | New. Why each choice was made |

---

### Task 1: Global theme

This also fixes three display bugs, all reproduced in Chrome on the production build:
- **Dark mode resets on every page load.** The security policy blocks the inline script in `index.html`, so the app starts in light mode and saves "light" over the visitor's choice.
- **The linked documents diagram draws black boxes.** The CSS looks for `.diagram-node rect`, but the class is on the `rect` itself.
- **Tables do not fill their card** when content is short: 742px in a 1260px card at a 1366px window.

**Files:**
- Create: `frontend/src/styles/theme.css`, `frontend/public/theme-init.js`, `docs/decisions/README.md`, `docs/decisions/0001-keep-current-stack-and-structure.md`, `docs/decisions/0002-one-theme-file.md`
- Modify: `frontend/src/styles/app.css`, `frontend/index.html`, `frontend/src/main.tsx`, `frontend/vite.config.ts`, `frontend/tsconfig.json`, `frontend/package.json`
- Test: `frontend/src/styles/theme.test.ts`

**Interfaces:**
- Produces: the CSS names below. Existing names keep their meaning; new ones are `--on-brand`, `--font-body`, `--font-heading`, `--backdrop`, `--panel-shadow`.

- [ ] **Step 1: Let tests read CSS**

In `vite.config.ts`, add `css: true` to `test`, and `build: { assetsInlineLimit: 0 }`. In `tsconfig.json`, add `"vite/client"` to `types`.

Why: without `css: true`, Vitest returns empty text for CSS files. Without the build setting, Vite may embed small font files as `data:` links, which the site's security policy blocks.

- [ ] **Step 2: Write the failing tests** in `theme.test.ts`

```ts
import app from './app.css?raw';
import theme from './theme.css?raw';

// block(css, selector) returns the names and values of one theme block as Record<string, string>
// contrast(a, b) is the WCAG 2 ratio of two #rrggbb colours
const light = block(theme, ':root');
const dark = { ...light, ...block(theme, "[data-theme='dark']") };

it('keeps colours out of app.css', () => {
  expect(app).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(/i);
});

const PAIRS = [
  ['--text', '--bg'], ['--text-2', '--neutral-soft'], ['--muted', '--bg'], ['--muted', '--surface-2'], ['--muted', '--neutral-soft'],
  ['--brand', '--bg'], ['--brand', '--brand-soft'], ['--on-brand', '--brand'], ['--on-brand', '--brand-2'],
  ['--green', '--green-soft'], ['--amber', '--amber-soft'], ['--red', '--red-soft'], ['--purple', '--purple-soft'],
];
it.each(PAIRS)('%s on %s is readable in light and dark', (fg, bg) => {
  expect(contrast(light[fg], light[bg])).toBeGreaterThanOrEqual(4.5);
  expect(contrast(dark[fg], dark[bg])).toBeGreaterThanOrEqual(4.5);
});
```

- [ ] **Step 3: Run and see them fail**

Run: `cd frontend && npx vitest run src/styles`
Expected: FAIL, `theme.css` not found.

- [ ] **Step 4: Create `theme.css`** by moving the two variable blocks out of `app.css`, with these values

| Name | Light | Dark |
|---|---|---|
| `--bg` | `#f6f7f9` | `#0f141b` |
| `--surface` | `#ffffff` | `#161d27` |
| `--surface-2` | `#f9fafb` | `#1c2531` |
| `--border` | `#e5e7eb` | `#263140` |
| `--border-strong` | `#d1d5db` | `#34414f` |
| `--text` | `#111827` | `#e6ebf2` |
| `--text-2` | `#4b5563` | `#b3bdca` |
| `--muted` | `#5b6472` | `#97a3b3` |
| `--brand` | `#1d4ed8` | `#5b9bf0` |
| `--brand-2` | `#1e40af` | `#7bb0f5` |
| `--brand-soft` | `#eff6ff` | `#1b2d48` |
| `--on-brand` | `#ffffff` | `#0f141b` |
| `--green` / `--green-soft` | `#065f46` / `#ecfdf5` | `#4cc184` / `#173626` |
| `--amber` / `--amber-soft` | `#9a3412` / `#ffedd5` | `#e3ab45` / `#3a2d14` |
| `--red` / `--red-soft` | `#991b1b` / `#fee2e2` | `#ef7a72` / `#3d1d1b` |
| `--purple` / `--purple-soft` | `#5b21b6` / `#ede9fe` | `#ad8cf0` / `#2a2140` |
| `--neutral-soft` | `#f3f4f6` | `#222c38` |
| `--backdrop` | `rgba(10, 15, 25, .35)` | same |
| `--panel-shadow` | `-4px 0 16px rgba(0, 0, 0, .12)` | same |

`--shadow`, `--radius`, `--rail` and `--top` keep their current values. Fonts: `--font-body: 'Inter Variable', system-ui, sans-serif` and `--font-heading: 'Space Grotesk Variable', var(--font-body)`.

- [ ] **Step 5: Update `app.css`**

- Primary button text and `.toggle-thumb` use `--on-brand` instead of `#fff`; the panel uses `--backdrop` and `--panel-shadow`.
- `:root` uses `--font-body`; `h1, h2, h3` and `.stat-value` use `--font-heading`.
- `.diagram-node rect` becomes `rect.diagram-node`, and `.diagram-node.is-center rect` becomes `rect.diagram-node.is-center`.
- Add `.dt table { width: 100%; border-collapse: collapse; }` and `.reader-title h1 { font-size: 19px; }`.

- [ ] **Step 6: Load fonts and theme**

Run `npm install @fontsource-variable/inter @fontsource-variable/space-grotesk`. In `main.tsx`, import both fonts, then `theme.css`, then `app.css`. Move the inline script from `index.html` unchanged into `public/theme-init.js`, and load it with `<script src="/theme-init.js"></script>` in the same place.

- [ ] **Step 7: Run everything**

Run: `npm test && npm run build`
Expected: all tests pass, and the build finishes with no errors.

- [ ] **Step 8: Check in the real container**

Run `cd ../deploy && ./deploy.sh`, then in the browser:
- Turn on dark mode and reload. Expected: it stays dark, with no security policy errors in the console.
- Open a document's Linked documents tab and choose Diagram. Expected: readable boxes in light and dark.
- Look at every page at 1920, 1366 and 390px. Expected: tables fill their card.

- [ ] **Step 9: Write the decision records**

Each record is one page: Problem, Options considered, Decision and why, What it costs, When to revisit. `README.md` is the index.

- **0001, keep current stack and structure.** Options: move to eqomply's React 17 list and folder tree, or stay. Stay: the app is already grouped by feature, has tests, and uses newer versions. Moving would rewrite working code and give up TypeScript, with nothing gained for visitors. Cost: the code is laid out differently from eqomply. Revisit if this app is merged into eqomply.
- **0002, one theme file.** Options: a UI library's theme, or CSS variables. CSS variables: already used, no new library, and dark mode changes values only. Cost: we maintain our own components.

- [ ] **Step 10: Commit**

```bash
git add frontend docs/decisions
git commit -m "Put the whole look in one theme file and fix dark mode, diagram and table width"
```

---

### Task 2: Count clicks in the API

**Files:**
- Create: `backend/src/main/resources/db/migration/V35__activity_count.sql`
- Create in `backend/src/main/java/com/eqomply/rbisimplify/activity/`: `ActivityAction.java`, `ActivityDtos.java`, `ActivityService.java`, `ActivityController.java`
- Create: `docs/decisions/0003-count-clicks-not-people.md`
- Modify: `backend/pom.xml`, `backend/src/main/java/com/eqomply/rbisimplify/admin/SecurityConfig.java`, `frontend/nginx.conf`, `README.md` (API section)
- Test: `ActivityServiceTest.java`, `ActivityControllerTest.java` in `backend/src/test/java/com/eqomply/rbisimplify/activity/`

**Interfaces:**
- Produces: `POST /api/activity`, public, returns 204. `GET /api/admin/activity?days=7`, editors only, returns `ActivityReport`.

```java
enum ActivityAction { OPEN_DOCUMENT, OPEN_TAB, OPEN_RBI }

// ActivityDtos
record ActivityRequest(@NotNull ActivityAction action, @NotBlank @Size(max = 60) String documentCode,
                       @Pattern(regexp = "full|summary|obligations|penalties|linked|compare") String tab,
                       boolean firstToday) {}
record DocumentClicks(String documentCode, String title, String type, long people, long opens, long rbiClicks) {}
record TabClicks(String tab, long clicks) {}
record ActivityReport(List<DocumentClicks> documents, List<TabClicks> tabs) {}

// ActivityService(NamedParameterJdbcTemplate jdbc)
void count(ActivityRequest request);
ActivityReport report(int days);
```

- [ ] **Step 1: Add the migration** (checked on PostgreSQL 16 after V1 to V34)

```sql
-- Daily totals only. Nothing about a visitor is stored, so there is nothing personal to protect or delete.
create table activity_count (
  day            date not null,
  -- Not a foreign key: the totals must stay when a document is deleted.
  document_code  varchar(60) not null,
  action         varchar(20) not null check (action in ('OPEN_DOCUMENT', 'OPEN_TAB', 'OPEN_RBI')),
  detail         varchar(30) not null default '',
  clicks         bigint not null default 0,
  people         bigint not null default 0,
  primary key (day, document_code, action, detail)
);
```

- [ ] **Step 2: Set up the database test**

Add in test scope: `spring-boot-testcontainers`, `org.testcontainers:junit-jupiter`, `org.testcontainers:postgresql` (versions come from Spring Boot). `ActivityServiceTest` uses `@JdbcTest`, `@AutoConfigureTestDatabase(replace = NONE)`, `@Import(ActivityService.class)`, `@Testcontainers(disabledWithoutDocker = true)` and a `postgres:16-alpine` container with `@ServiceConnection`.

Why a real database: the query and migrations are PostgreSQL-specific.

- [ ] **Step 3: Write the failing service tests**

`open(code, firstToday)` is a test helper that counts `OPEN_DOCUMENT`. `CODE` is any code read from the `document` table.

```java
@Test void countsPeopleAndOpens() {
    open(CODE, true); open(CODE, false); open(CODE, true);          // two people, one came back
    DocumentClicks d = service.report(7).documents().get(0);
    assertEquals(2, d.people()); assertEquals(3, d.opens());
}
@Test void countsClicksToRbiSeparately() { /* one OPEN_RBI */ assertEquals(1, d.rbiClicks()); assertEquals(0, d.opens()); }
@Test void addsUpTabsAcrossDocuments()   { /* summary on two documents */ assertEquals(List.of(new TabClicks("summary", 2)), service.report(7).tabs()); }
@Test void refusesAnUnknownDocument()    { assertThrows(NotFoundException.class, () -> open("no-such-code", true)); }
@Test void keepsTotalsOfADeletedDocument() { /* open, delete the document row */ assertEquals(CODE, d.title()); }
@Test void leavesOutOlderDays()          { /* a row dated 7 days ago */ assertTrue(service.report(7).documents().isEmpty()); }
@Test void mostPeopleFirst()             { /* two documents */ assertEquals(List.of(POPULAR, CODE), codes(service.report(7))); }
@Test void refusesABadPeriod()           { assertThrows(IllegalArgumentException.class, () -> service.report(0)); }
```

- [ ] **Step 4: Write the failing endpoint tests** with `@WebMvcTest(ActivityController.class)`, `@Import(SecurityConfig.class)`, and `@MockitoBean` for `ActivityService` and `AppUserRepository`

```java
@Test void visitorClickIsCounted()                { /* post, csrf() */ status().isNoContent(); verify(service).count(any()); }
@Test @WithMockUser void editorClickIsNotCounted() { status().isNoContent(); verify(service, never()).count(any()); }
@Test void refusesAnUnknownAction()               { /* "DELETE_ALL" */ status().isBadRequest(); }
@Test void refusesAnUnknownTab()                  { /* "tab": "x" */ status().isBadRequest(); }
@Test void visitorCannotReadTheReport()           { status().isUnauthorized(); }
@Test @WithMockUser void editorReadsTheReport()   { /* no days given */ verify(service).report(7); }
```

Run: `cd backend && mvn test -Dtest='Activity*'`. Expected: compile error, classes missing.

- [ ] **Step 5: Implement the service**

`count` is one statement. It checks the document, picks the day, and adds safely when two people click at once:

```sql
insert into activity_count (day, document_code, action, detail, clicks, people)
select (now() at time zone 'Asia/Kolkata')::date, code, :action, :detail, 1, :people
  from document where code = :code
on conflict (day, document_code, action, detail)
do update set clicks = activity_count.clicks + 1, people = activity_count.people + excluded.people
```

`people` is 1 when `firstToday` is true, otherwise 0. `detail` is the tab for `OPEN_TAB`, otherwise empty. If no row changed, throw `NotFoundException`.

`report`: `days` must be 1 to 365, and covers today and the days before it (`day > today - days`). Documents are sorted by people, then opens, then title. The title is `coalesce(short_title, title, document_code)` through a left join.

- [ ] **Step 6: Implement the controller**

Do not count when the `Authentication` argument is present, because that is an editor. In `SecurityConfig`, add `/api/activity` to the public POST paths. Leave CSRF protection on: the website's `request()` already sends the token.

- [ ] **Step 7: Limit how fast one visitor can post**

At the top of `nginx.conf`, outside `server`:

```nginx
limit_req_zone $binary_remote_addr zone=activity:10m rate=60r/m;
```

Inside `server`, before `location /api/` (limit behaviour checked on Nginx):

```nginx
  # Public write, so limit it per visitor. The real address comes from Caddy or the host's Nginx;
  # without these lines every visitor would share one limit. It is used only for the limit, not logged.
  location = /api/activity {
    set_real_ip_from 10.0.0.0/8;
    set_real_ip_from 172.16.0.0/12;
    set_real_ip_from 192.168.0.0/16;
    real_ip_header X-Forwarded-For;
    real_ip_recursive on;
    limit_req zone=activity burst=20 nodelay;
    limit_req_status 429;
    access_log off;
    client_max_body_size 2k;
    proxy_pass http://api:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
  }
```

- [ ] **Step 8: Run everything**

Run: `mvn test`. Expected: BUILD SUCCESS, with 8 service and 6 endpoint tests run and 0 skipped. Docker must be running: a skipped test is not a pass.
Run `./deploy.sh`, then send 40 quick POSTs to `/api/activity` with `curl`. Expected: 403 for about the first 21 (no CSRF token), then 429.

- [ ] **Step 9: Write decision 0003, count clicks, not people's identity**

Options: visitor login, Google Analytics, an event per click with a random visitor ID, or daily totals. Daily totals: they answer "how many people opened this", keep the table small, and store nothing personal. Cost: we can't follow one visitor, and someone who opens a document on three days counts as three. The numbers are a guide, since a visitor could send false clicks. Revisit if the product needs per-customer reports.

- [ ] **Step 10: Commit**

```bash
git add backend frontend/nginx.conf docs README.md
git commit -m "Count how many people open each document"
```

---

### Task 3: Send clicks from the website

**Files:**
- Create: `frontend/src/features/activity/activity.ts`
- Modify: `frontend/src/components/DocBits.tsx`, and `ReaderPage.tsx`, `DocumentsPage.tsx`, `OverviewPage.tsx`, `HelpPage.tsx`, `SetupPage.tsx` in `frontend/src/pages/`
- Test: `frontend/src/features/activity/activity.test.ts`, `frontend/src/pages/ReaderPage.test.tsx`

**Interfaces:**
- Consumes: `POST /api/activity` from Task 2.
- Produces: `countClick(action: 'OPEN_DOCUMENT' | 'OPEN_TAB' | 'OPEN_RBI', documentCode: string, tab?: string): void`

- [ ] **Step 1: Write the failing tests**

```ts
// sent() is a test helper returning the JSON bodies posted to /api/activity
it('marks the first open of the day only', () => {
  countClick('OPEN_DOCUMENT', 'md-1'); countClick('OPEN_DOCUMENT', 'md-1'); countClick('OPEN_DOCUMENT', 'md-2');
  expect(sent().map((b) => b.firstToday)).toEqual([true, false, true]);
});
it('starts again on a new day in India', () => {
  vi.setSystemTime('2026-12-26T18:00:00Z'); countClick('OPEN_DOCUMENT', 'md-1');   // 23:30 on 26 Dec in India
  vi.setSystemTime('2026-12-26T19:00:00Z'); countClick('OPEN_DOCUMENT', 'md-1');   // 00:30 on 27 Dec in India
  expect(sent().map((b) => b.firstToday)).toEqual([true, true]);
});
it('sends only the click', () => {
  countClick('OPEN_TAB', 'md-1', 'summary');
  expect(sent()[0]).toEqual({ action: 'OPEN_TAB', documentCode: 'md-1', tab: 'summary', firstToday: false });
});
it('stays silent when the API fails', () => { /* fetch rejects */ expect(() => countClick('OPEN_RBI', 'md-1')).not.toThrow(); });
it('stays silent when storage is blocked', () => { /* localStorage.getItem throws */ expect(() => countClick('OPEN_RBI', 'md-1')).not.toThrow(); });
```

In `ReaderPage.test.tsx`: opening `/documents/md-1` sends one `OPEN_DOCUMENT`; pressing Summary sends one `OPEN_TAB` with `summary`; pressing the RBI button sends one `OPEN_RBI`.

- [ ] **Step 2: Run and see them fail**

Run: `npx vitest run src/features/activity src/pages/ReaderPage.test.tsx`
Expected: FAIL, `activity.ts` not found.

- [ ] **Step 3: Implement `activity.ts`**

Keep `{ day, codes }` in `localStorage` under `rbi.openedToday`, replaced when the day changes. It never leaves the browser; only `firstToday` does, and only `OPEN_DOCUMENT` can set it to true. If storage is blocked, send `firstToday: false`, so people are undercounted rather than overcounted. Send with the existing `request()`, `method: 'POST'` and `keepalive: true`, and swallow errors in one place with a comment saying why.

- [ ] **Step 4: Count the clicks**

- `ReaderPage`: count `OPEN_DOCUMENT` in an effect once the document has loaded, once per document code. Count `OPEN_TAB` in the tab change handler. In development, React's StrictMode sends the first one twice; production does not.
- `RbiButton`: add a `code?: string` prop and count `OPEN_RBI` on click when it is set. Pass `code` at all four places it is used.

- [ ] **Step 5: Correct two lines on the site**

"Nothing leaves your browser." (`SetupPage`) and "Your answers stay in your browser." (`HelpPage`) are already untrue: the answers are sent to the API to work out what applies.

- Both become: "Your answers are used only to work out what applies to you."
- Don't add "we don't store them": the answers are in the page request's address, which Nginx writes to its access log.
- Add to Help: "We count how many times each document is opened. The count doesn't include who opened it."

- [ ] **Step 6: Run everything and commit**

Run: `npm test && npm run build`. Expected: all pass.

```bash
git add frontend
git commit -m "Send document clicks to the counter"
```

---

### Task 4: Click summary for editors

**Files:**
- Create: `frontend/src/pages/admin/AdminActivityPage.tsx`
- Modify: `frontend/src/api/admin.ts`, `frontend/src/App.tsx`, `frontend/src/pages/admin/AdminLayout.tsx`
- Test: `frontend/src/pages/admin/AdminActivityPage.test.tsx`

**Interfaces:**
- Consumes: `GET /api/admin/activity?days=` from Task 2.
- Produces: `adminApi.activity(days: number)`, with TypeScript types matching the Java records.

- [ ] **Step 1: Write the failing tests** with a mocked API

```tsx
// md-1 "KYC Directions": 100 people, 140 opens, 25 RBI clicks. md-2 "Governance Directions": 1 person, 1 open, 0 RBI clicks.
expect(await screen.findByText('Most read: KYC Directions, opened by 100 people')).toBeInTheDocument();
expect(rowOf('KYC Directions')).toHaveTextContent('100');
expect(rowOf('KYC Directions')).toHaveTextContent('140');
// Pressing "1 month" calls adminApi.activity(30)
// With no documents: "Nobody opened a document in this period."
```

- [ ] **Step 2: Run and see them fail**

Run: `npx vitest run src/pages/admin`. Expected: FAIL, page not found.

- [ ] **Step 3: Build the page** at `/admin/activity`, with a "What people read" link in the admin menu

Use only existing components:

1. **Period** (`Segmented`): Today (`1`), 1 week (`7`, default), 1 month (`30`), 3 months (`90`), 1 year (`365`).
2. **Headline:** "Most read: {title}, opened by {n} people", or "1 person".
3. **Cards** (`StatCard`): Documents opened, Total opens, Clicks to RBI's website.
4. **Documents** (`DataTable`): Document, Type, People, Opens, RBI clicks. Sortable and searchable, most people first. The title links to the document.
5. **Tabs used:** tab name and clicks, most used first.
6. **Note:** "A person is counted once per document per day on each browser. Editors' own clicks aren't counted."

- [ ] **Step 4: Run everything**

Run: `npm test && npm run build`. Expected: all pass.

- [ ] **Step 5: Try it end to end**

Run `./deploy.sh`. In a private window, open one circular, reload it twice, change tab once, and press the RBI button. In another window, sign in as an editor and open "What people read".
Expected: 1 person, 3 opens, 1 RBI click, 1 tab click. Open a circular while signed in as an editor and refresh: the numbers don't change. Check the page in dark mode and at 390px.

- [ ] **Step 6: Commit**

```bash
git add frontend
git commit -m "Show editors how many people read each document"
```
