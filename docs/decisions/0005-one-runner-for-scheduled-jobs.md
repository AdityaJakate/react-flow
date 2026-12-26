# 0005: One runner for every scheduled job, history kept in memory

Date: 26 December 2026. Status: accepted.

## Problem

Editors should see each background job's last runs and start one by hand, without ever starting the same job twice: from its schedule, from the new Scheduled jobs screen, or from the older Read now, Simplify now and Check now buttons.

## Options considered

1. **Leave each service to guard itself.** Each already had its own flag, but the RSS check had none, and nothing kept a history.
2. **A job table in the database.** History would survive restarts, but it needs a migration while other work also adds migrations.
3. **One runner in the app.** Every way of starting a job goes through `JobRunner`, which claims the job with one compare-and-set and keeps the last 10 runs in memory.

## Decision and why

One runner. `JobScheduler` owns every schedule and the first RBI import a minute after start; scheduled runs still run one after another on Spring's scheduler thread, as before, so the 03:30 AI run waits for a long 01:30 import. A job that can't run here (no AI key) isn't fired by its schedule. Each service keeps its own guard as a second check.

## What it costs

The history starts empty after every restart or deploy. A run started by hand can overlap a different job's scheduled run, as the old buttons already allowed.

## When to revisit

If editors need history across restarts or a record of runs older than the last 10: add a `job_run` table then.
