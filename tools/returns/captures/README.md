# What was read from RBI for the returns register (26 Dec 2026)

Read with a cloud browser's accessibility snapshot (cell text exactly as the page shows it). `curl` cannot reach
rbi.org.in from the build machine, and WebFetch summarises long cells, so neither was used for the rows.

| File | Page | What it holds |
|---|---|---|
| `all-returns-rows.tsv` | https://www.rbi.org.in/scripts/BS_Listofallreturns.aspx ("LIST OF RETURNS SUBMITTED TO RBI", "Last Updated On: Dec 09, 2026") | All 227 numbered rows: S.No., Return Name, Frequency, Department Concerned, Reporting Entity required to submit the return, Reporting Mode. Row 226 holds six returns in one row; it is split into 226.1-226.6 because every one of its cells lists the six in the same order. |
| `returns-id14.json` | https://www.rbi.org.in/scripts/BS_Listofallreturns.aspx?id=14 | The 17 rows of that page (NBFCs and ARCs, Department of Supervision), with the related Directions' links. They are rows 164-178, 186 and 198 of the full list. |

Not copied: the Return Description, Details of Related Circulars and Reporting Format columns of the full list
(only for the 17 NBFC rows are the related Directions kept). The id=14 page links no sibling pages for other entity
groups, so none was opened.

Rows 52 and 128 each hold two or three returns in one row whose cells cannot be split with certainty; they are kept as
one row each, with RBI's cell text joined as the page shows it.
