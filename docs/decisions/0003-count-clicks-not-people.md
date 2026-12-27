# 0003: Count clicks, not who clicked

Date: 26 December 2026. Status: accepted, amended by [0006](0006-count-clicks-by-entity-type.md) (entity type in the daily totals).

## Problem

Editors want to know which RBI documents people read, such as "100 people opened this circular", without the site learning who those people are.

## Options considered

1. **Visitor login.** Exact numbers per person, but nobody should need an account to read RBI's documents.
2. **Google Analytics or a similar service.** Detailed reports, but every visit goes to another company, the security policy has to allow its script, and visitors may need a cookie notice.
3. **One row per click with a random visitor ID.** Lets us follow a visitor across days, but the table grows with every click and the ID is personal data we would have to protect and delete.
4. **Daily totals.** One row per document, action and day. The browser says whether this is its first open of that document today; the API only adds one to a total.

## Decision and why

Daily totals, in the `activity_count` table. They answer "how many people opened this", keep the table small, and store nothing personal: no name, ID, IP address, entity type (until 0006) or time of a single click. The upsert adds safely when two people click at once, and it reads the document table, so made-up document codes are never counted. Signed-in editors are not counted. Nginx limits each address to a short burst, and uses the address only for that limit.

## What it costs

We can't follow one visitor. Someone who opens a document on three days counts as three people, and someone who uses two browsers counts as two. Anyone could send false clicks within the rate limit, so the numbers are a guide, not an audit.

## When to revisit

If the product needs reports per customer, which would need sign-in and a privacy notice.
