# 0006: Count clicks by entity type too

Date: 27 December 2026. Status: accepted. Amends [0003](0003-count-clicks-not-people.md).

## Problem

Editors want to know who reads what by kind of reader, such as "people looking at NBFC rules opened these documents", today and over 7, 30 and 90 days and all time. Decision 0003 stores no entity type, so the totals can't be split that way.

## Options considered

1. **Keep 0003 as it is.** Nothing more is stored, but the question can't be answered.
2. **Work the type out from the document.** A document's rule names the entity types it covers, but many documents cover several types, and a reader of a bank circular may be an NBFC checking it. It would guess, not count.
3. **One row per click with the visitor's profile.** Exact, but it is the per-visitor record that 0003 turned down.
4. **The visitor's own pick, inside the daily total.** The browser already keeps the entity type the visitor picked on the setup page. It sends that code with each click, and the API adds one to the day's total for that document, action and entity type.

## Decision and why

Option 4. `activity_count` gets an `entity_type` column (migration V51) and it joins the primary key, so there is one total per day, document, action, tab and entity type. `''` means the visitor hasn't picked one. The type is stored only when it is a code in `entity_type`, checked inside the same upsert, so made-up values count as not picked and never become rows of their own.

It is still only a daily total. No ID, IP address or time of a single click is stored, and the entity type is the visitor's own choice in their browser, not something we learn about them. Everything else in 0003 stands: signed-in editors are not counted, and Nginx's rate limit uses the address only for that limit.

## What it costs

The table grows by up to the number of entity types for each day, document and action, which is still small. A visitor who changes their pick during a day counts once under each type. The type is not checked against who the visitor really is, so like every other number here it is a guide, not an audit. Totals from before V51 all count as not picked.

## Deploying

Stop the old API before starting the new one. After V51 the old upsert's `on conflict` no longer matches the primary key, so an old instance still running would fail on every click.

## When to revisit

If a total per entity type could point to one person, for example a type with very few readers, or if the product needs anything about a visitor beyond their own pick.
