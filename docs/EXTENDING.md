# Extending RBI Simplify

The site is deliberately small, but the pieces are cut so that it can grow into a compliance tool without a rewrite. This page lists the extension points.

## 1. Add an entity type

Entity types live in the `entity_type` table and in a seed pack. Each one has an **attribute schema**: a JSON list of questions the visitor answers on the setup screen.

```json
{
  "code": "SFB",
  "name": "Small finance bank",
  "regulator": "RBI",
  "loaded": true,
  "attributeSchema": {
    "fields": [
      { "key": "listed", "label": "Listed on a stock exchange?", "type": "yesno" },
      { "key": "activities", "label": "Activities", "type": "multi",
        "options": [{ "value": "forex", "label": "Foreign exchange" }] }
    ]
  }
}
```

Field types are `select`, `yesno`, `multi` and `text`. The website draws the form from the schema with the reusable `DynamicForm` component, so a new entity type needs no frontend change. Set `loaded` to `true` once its documents are in.

## 2. Add a data pack

A data pack is one JSON file in `backend/src/main/resources/seed/` with `regulator`, `entityTypes`, `documents`, `obligations` and `penalties`. Every `*.json` file in that folder is loaded (change the pattern with `SEED_FILES`). The seed loader loads a pack once (it skips a pack whose first document already exists); after that, editors work through the admin area. A pack document whose link is an RBI Master Direction fills in the catalogue row with the same RBI id instead of adding a second row, and a pack entity type fills in the type of the same code. Catalogue rows come from migrations (`source_listing` and `document.external_id`, see `V2` and `V3`).

## 3. Write who a document applies to

Each document has an `applicability` rule, a small JSON tree:

```json
{ "all": [
    { "attr": "entityType", "is": "NBFC" },
    { "attr": "layer", "in": ["Middle Layer", "Upper Layer"] },
    { "not": { "attr": "nbfcType", "is": "NOFHC" } },
    { "any": [
        { "attr": "takesDeposits", "is": "yes" },
        { "attr": "activities", "has": "securitisation" } ] } ] }
```

`all`, `any` and `not` combine conditions. A condition reads one profile attribute with `is`, `in`, `notIn` or `has` (for multi-select answers). A missing rule means the document applies to everyone. Rules are checked when saved, so a bad rule is refused with a message.

## 4. Swap the applicability engine

`ApplicabilityEngine` is an interface with `matches(rule, profile)` and `validate(rule)`. `JsonRuleEngine` is the default bean. A compliance product can register its own bean (for example one that calls an existing rules service) and every screen and API uses it.

## 5. Add another regulator

Regulators (RBI, and later SEBI, IRDAI, PFRDA and others) are rows in the `regulator` table. Documents, entity types and feed sources all point at a regulator, so a second regulator is a new data pack and new feed sources, not a schema change.

## 6. Hook compliance work onto new documents

When an editor publishes a document, the API raises a Spring `DocumentPublishedEvent` with the document's code. A compliance module can listen for it with `@EventListener` and, for example, create tasks from the document's obligations for every client whose profile the rule matches.

Obligations are already stored as their own rows (title, steps, due date, priority and their own applicability rule), so they are the natural unit for tasks, owners, evidence and sign-off in a tracker.

## 7. Reuse the frontend components

`frontend/src/components/ui` holds the shared pieces every screen is built from: `DataTable` (sort, search, pagination), `DynamicForm`, `Tabs`, `Segmented`, `Toggle`, `Card`, `StatCard`, `Collapse`, `SidePanel`, `Badge`, `Button`, `PageHeader` and the loading, error and empty states. They take data through props and hold no RBI-specific logic, so a compliance screen can use them as they are. Colours come from CSS variables in `src/styles/app.css`, with light and dark themes.

## 8. New items from RBI

`RssIngestService` reads the feeds in the `feed_source` table on the `INGEST_CRON` schedule and puts new items in the admin inbox. An editor adds an item as a document or ignores it. A later step could draft the summary and rule for the editor to check.

The full-text import (`ingest/rbi/`) is separate: `RbiPageParser` turns an RBI page into chapters and paragraphs, `RbiTextFacts` picks the summary sentences and the entity types a text names, and `RbiImportService` stores them. To read another regulator's pages, write a parser for its layout that returns the same `Page` record. The AI step (`ai/`) sits on top: `AiSimplifyService` builds a prompt from the stored paragraphs, `AiConfig` picks the provider from the keys that are set, `ClaudeSimplifier` calls Claude with a structured-output schema (`AiResult`), `OpenAiStyleSimplifier` calls every other provider through its OpenAI-style chat API, and the service keeps only obligations and penalties that cite real paragraph numbers. To add a provider with an OpenAI-style API, add five lines under `app.ai.providers` in `application.yml` (name, key, address, default model, and the request field that caps the answer's length), pass its variables through `deploy/docker-compose.yml`, and add its display name to `AI_NAMES` in `AdminInboxPage.tsx`; no Java is needed, and the list's order is the order providers are tried. For a provider with some other API, implement the `Simplifier` interface and return it from `AiConfig`. See decision 0004. To have an editor check AI text before it shows, filter on `summary_kind = 'ai'` and `obligation.source = 'ai'`.
