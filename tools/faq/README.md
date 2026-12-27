# RBI FAQs: what was read here, and what the server reads

RBI's FAQ index is https://www.rbi.org.in/Scripts/FAQDisplay.aspx: about 100 FAQs under 15 department headings, each
row "date + title" linking `FAQDisplay.aspx?Id=N` (some rows link only the date and put the title on a PDF link; some
FAQs are only a PDF). One FAQ page shows "Date : …", the title, then the questions and answers, sometimes under
lettered section headings, sometimes with annexes (pictures) at the end.

The app reads them itself on the server: `faq/FaqImporter` is a step of the nightly RBI import (same switch,
`app.rbi-import.enabled`), reads RBI at most every `app.faq.interval-days` days (default 7), one request at a time with
the import's pause, at most `app.faq.max-pages` pages (default 250). `faq/FaqLinkBackfill` rebuilds the links from
questions to our documents at start-up and every night.

## Read on 26 Dec 2026 (cloud browser, accessibility snapshot = the text as the page shows it)

| Page | Read | Used for |
|---|---|---|
| FAQ index, https://www.rbi.org.in/Scripts/FAQDisplay.aspx | whole | `backend/src/test/resources/rbi/faq-index-part.html` (some rows) |
| "All you wanted to know about ARCs", https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179 (Date: Sep 11, 2026) | whole, all 16 questions | `captures/faq-179-arcs.txt` -> fixture + seed `V49__rbi_faq_arcs.sql` |
| "All you wanted to know about NBFCs", https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=92 (Date: Nov 11, 2026) | whole (62 questions in A-G, Q1-Q13 in H, 2 picture annexes) | `captures/faq-92-nbfcs-part.txt` (12 questions) -> fixture only, not seeded |

The browser shows text and links, not tags, so the fixtures' markup is a stand-in (each says so in its header).
WebFetch reported that question lines are not `<b>` in the HTML (they look bold on screen, so probably a CSS class).
`FaqPageParser` therefore goes by the text's shape; see its Javadoc. Spaces next to links are as the browser's text
shows them; RBI's HTML may differ by a space there. The server's first read replaces the seed anyway (V49 has no
content hash).

No FAQ on RBI's index is about KYC on its own; KYC questions are inside the ARC FAQ (Q13-Q16) and the NBFC FAQ (H, Q12).

## Regenerate

```
python3 -I build_faq.py fixture captures/faq-179-arcs.txt     > ../../backend/src/test/resources/rbi/faq-179-arcs.html
python3 -I build_faq.py fixture captures/faq-92-nbfcs-part.txt > ../../backend/src/test/resources/rbi/faq-92-nbfcs-part.html
python3 -I build_faq.py sql captures/faq-179-arcs.txt          > ../../backend/src/main/resources/db/migration/V49__rbi_faq_arcs.sql
```

`FaqImporterIntegrationTest` checks that the seed equals what `FaqPageParser` reads from the fixture.
