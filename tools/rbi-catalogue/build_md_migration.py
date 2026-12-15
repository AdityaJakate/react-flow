#!/usr/bin/env python3
"""Builds the Flyway migration that loads RBI's Master Directions catalogue.

Input: md/<did>.txt files, one line per entry as `id|YYYY-MM-DD|title`, copied from
RBI's Master Directions listing pages (https://rbi.org.in/scripts/BS_ViewMasterDirections.aspx?did=N).
Output: V3__rbi_master_directions.sql. Only what RBI lists is loaded: id, date, title,
"updated as on" note, listing and link. No summaries or obligations are written here.
"""
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).parent
LISTING_URL = "https://rbi.org.in/scripts/BS_ViewMasterDirections.aspx?did={}"
DOC_URL = "https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id={}"

# did -> (category, listing name, entity type codes the listing is for; None = by activity)
LISTINGS = {
    403: ("Regulation", "Commercial Banks", ["SCB"]),
    404: ("Regulation", "Small Finance Banks", ["SFB"]),
    405: ("Regulation", "Payments Banks", ["PB"]),
    406: ("Regulation", "Local Area Banks", ["LAB"]),
    407: ("Regulation", "Regional Rural Banks", ["RRB"]),
    408: ("Regulation", "Urban Co-operative Banks", ["UCB"]),
    409: ("Regulation", "Rural Co-operative Banks", ["RCB"]),
    410: ("Regulation", "All India Financial Institutions", ["AIFI"]),
    411: ("Regulation", "Non-Banking Financial Companies", ["NBFC"]),
    412: ("Regulation", "Asset Reconstruction Companies", ["ARC"]),
    413: ("Regulation", "Credit Information Companies", ["CRIC"]),
    419: ("Supervision", "Commercial Banks", ["SCB"]),
    420: ("Supervision", "Small Finance Banks", ["SFB"]),
    421: ("Supervision", "Payments Banks", ["PB"]),
    422: ("Supervision", "Local Area Banks", ["LAB"]),
    423: ("Supervision", "Regional Rural Banks", ["RRB"]),
    424: ("Supervision", "Urban Co-operative Banks", ["UCB"]),
    425: ("Supervision", "Rural Co-operative Banks", ["RCB"]),
    426: ("Supervision", "All India Financial Institutions", ["AIFI"]),
    427: ("Supervision", "Non-Banking Financial Companies", ["NBFC"]),
    428: ("Supervision", "Asset Reconstruction Companies", ["ARC"]),
    429: ("Supervision", "Credit Information Companies", ["CRIC"]),
    334: ("Subject", "Banker and Debt Manager to Government", None),
    386: ("Subject", "Banker to Governments and Banks", None),
    338: ("Subject", "Consumer Education and Protection", None),
    343: ("Subject", "Financial Inclusion and Development", None),
    336: ("Subject", "Financial Market", None),
    432: ("Subject", "FEMA - Capital Account", None),
    433: ("Subject", "FEMA - Current Account", None),
    434: ("Subject", "FEMA - Others", None),
    339: ("Subject", "Issuer of Currency", None),
    344: ("Subject", "Payment and Settlement System", None),
}

# Entity types. Names and descriptions for the first nine match the seed pack.
ENTITY_TYPES = [
    ("NBFC", "Non-banking financial company (NBFC)", "Companies registered with RBI under section 45-IA of the RBI Act, 1934, including housing finance companies."),
    ("SCB", "Commercial bank", "Scheduled commercial banks."),
    ("SFB", "Small finance bank", "Small finance banks."),
    ("PB", "Payments bank", "Payments banks."),
    ("UCB", "Urban co-operative bank", "Primary (urban) co-operative banks."),
    ("RRB", "Regional rural bank", "Regional rural banks."),
    ("ARC", "Asset reconstruction company", "Asset reconstruction companies."),
    ("AIFI", "All India financial institution", "Such as NABARD, SIDBI, NHB and EXIM Bank."),
    ("PA", "Payment aggregator", "Payment aggregators and gateways."),
    ("LAB", "Local area bank", "Local area banks."),
    ("RCB", "Rural co-operative bank", "State co-operative banks and district central co-operative banks."),
    ("CRIC", "Credit information company", "Credit information companies (credit bureaus)."),
]

# For subject listings, a title that names an entity type is for that type only.
TITLE_TYPES = [
    (r"\(Commercial Banks\b|\[Commercial Banks\b", "SCB"),
    (r"Small Finance Banks", "SFB"),
    (r"\bPayments Banks", "PB"),
    (r"Regional Rural Banks", "RRB"),
    (r"Rural Co-operative Banks", "RCB"),
    (r"Non-Banking Financial Companies", "NBFC"),
    (r"Credit Information Companies", "CRIC"),
    (r"Payment Aggregator", "PA"),
]

TYPE_NAMES = {c: n for c, n, _ in ENTITY_TYPES}
UPDATED = re.compile(r"\s*\((Updated as on [^)]+)\)")
EFFECTIVE = re.compile(r"\s*\((Effective from [^)]+)\)")
SUPERSEDED = re.compile(r"\[superseded by ([^\]]+)\]", re.I)


def q(s):
    return "null" if s is None else "'" + s.replace("'", "''") + "'"


def short_title(title):
    t = re.sub(r"^(Master Directions?\s*[–-]\s*|Master Directions? on\s+)", "", title)
    t = re.sub(r"^Reserve Bank of India\s*", "", t)
    m = re.match(r"^[(\[](.+)[)\]]\s*((?:Supervisory\s+)?(?:Directions?|Guidelines).*)$", t)
    if m:
        t = f"{m.group(1)} {m.group(2)}"
    t = SUPERSEDED.sub("", t).strip()
    return t[:200]


def build():
    entries = []
    seen = set()
    for did, (cat, name, types) in LISTINGS.items():
        f = HERE / "md" / f"{did}.txt"
        for n, line in enumerate(f.read_text(encoding="utf-8").splitlines()):
            if not line.strip():
                continue
            rid, date, title = line.split("|", 2)
            if not rid.isdigit():
                sys.exit(f"{f}: entry without an RBI id: {line}")
            if rid in seen:
                sys.exit(f"duplicate RBI id {rid}")
            seen.add(rid)
            updated = UPDATED.search(title)
            effective = EFFECTIVE.search(title)
            superseded = SUPERSEDED.search(title)
            clean = EFFECTIVE.sub("", UPDATED.sub("", title)).strip()
            if types is None:
                found = [code for pat, code in TITLE_TYPES if re.search(pat, clean)]
                applies_to = found or None
            else:
                applies_to = types
            if applies_to:
                rule = {"attr": "entityType", "in": applies_to}
                who = ", ".join(TYPE_NAMES[c] for c in applies_to)
                reason = f"RBI lists this in its {cat.lower()} directions for {name}." if types else \
                    f"RBI lists this under {name}, and its title names it for: {who}."
                not_reason = f"RBI lists this for {who} only." if types else \
                    f"Its title names it for: {who}."
                addressee = name if types else who
            else:
                # Subject directions apply by activity (dealing in forex, issuing PPIs ...), not by entity type.
                rule = {"attr": "entityType", "in": []}
                reason = None
                not_reason = (f"RBI files this under {name}. It applies by what an entity does, not by its type, "
                              "so it isn't marked for you. Check who it covers on RBI's site.")
                addressee = f"By activity ({name})"
            if superseded:
                status = "Superseded"
            elif updated:
                status = updated.group(1)
            else:
                status = "Listed by RBI"
            entries.append(dict(
                rid=rid, did=did, date=date, title=clean, short=short_title(clean),
                updated=updated.group(1) if updated else None,
                effective=effective.group(1).replace('Effective from ', '') if effective else None,
                status=status, rule=rule, reason=reason, not_reason=not_reason, addressee=addressee,
            ))
    return entries


def sql(entries):
    out = [
        "-- RBI Master Directions catalogue, as listed on RBI's Master Directions pages.",
        "-- Generated by rbi-tools/build_md_migration.py. Metadata and links only: open the RBI link for the text.",
        "",
        "insert into regulator(code, name, website) values ('RBI', 'Reserve Bank of India', 'https://www.rbi.org.in')",
        "  on conflict (code) do nothing;",
        "",
        "insert into entity_type(regulator_id, code, name, description, loaded, sort_order) values",
    ]
    rows = [f"  ((select id from regulator where code = 'RBI'), {q(c)}, {q(n)}, {q(d)}, true, {i})"
            for i, (c, n, d) in enumerate(ENTITY_TYPES)]
    out.append(",\n".join(rows))
    out.append("  on conflict (code) do update set loaded = true;")
    out.append("")
    out.append("insert into source_listing(regulator_id, external_id, category, name, url, sort_order) values")
    rows = [f"  ((select id from regulator where code = 'RBI'), {q(str(did))}, {q(cat)}, {q(name)}, {q(LISTING_URL.format(did))}, {i})"
            for i, (did, (cat, name, _)) in enumerate(LISTINGS.items())]
    out.append(",\n".join(rows))
    out.append("  on conflict (regulator_id, external_id) do nothing;")
    out.append("")
    out.append("insert into document(regulator_id, code, doc_type, title, short_title, issued_on, effective_text, status,")
    out.append("                     addressee, source_url, action_label, applicability, reason, not_reason,")
    out.append("                     external_id, listing_id, updated_as_on) values")
    rows = []
    for e in entries:
        rows.append("  ((select id from regulator where code = 'RBI'), "
                    f"{q('md-' + e['rid'])}, 'Master Direction', {q(e['title'])}, {q(e['short'])}, date {q(e['date'])}, "
                    f"{q(e['effective'])}, {q(e['status'])}, {q(e['addressee'])}, {q(DOC_URL.format(e['rid']))}, "
                    f"null, {q(json.dumps(e['rule']))}::jsonb, {q(e['reason'])}, {q(e['not_reason'])}, "
                    f"{q(e['rid'])}, (select l.id from source_listing l join regulator r on r.id = l.regulator_id "
                    f"where r.code = 'RBI' and l.external_id = {q(str(e['did']))}), {q(e['updated'])})")
    out.append(",\n".join(rows))
    out.append("  on conflict (regulator_id, external_id) do update set")
    out.append("    listing_id = excluded.listing_id,")
    out.append("    updated_as_on = coalesce(document.updated_as_on, excluded.updated_as_on);")
    out.append("")
    return "\n".join(out)


if __name__ == "__main__":
    entries = build()
    target = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "V3__rbi_master_directions.sql"
    target.write_text(sql(entries), encoding="utf-8")
    by = {}
    for e in entries:
        key = LISTINGS[e["did"]][0]
        by[key] = by.get(key, 0) + 1
    print(f"{len(entries)} Master Directions written to {target}", by)
