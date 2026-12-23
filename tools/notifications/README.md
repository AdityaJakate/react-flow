# RBI notifications catalogue

`new.tsv` lists the notifications on RBI's Notifications page (https://www.rbi.org.in/Scripts/NotificationUser.aspx)
issued from November 28, 2025, that the app didn't already hold: RBI's id, the date and RBI's title.
`md.txt` is the directions the app held when this was built (`external_id|code|title`), and `changes.json`
maps each amendment or repeal to the direction its title names; `build_v19.py` adds the few whose titles name it differently.

`python3 build_v19.py` writes `V19__rbi_notifications.sql`. Summaries, obligations and penalties for these
notifications are written later, in their own migrations, with `tools/ai-summaries/build_ai_migration.py`.

`new_v34.tsv` and `build_v34.py` do the same for the 12 notifications issued from December 16 to 22, 2026.
`python3 build_v34.py` prints the catalogue part of `V34__rbi_notifications_late_december2026.sql`; the rest of that file
is `build_ai_migration.py` run on `tools/ai-summaries/v34-codes.txt`.
