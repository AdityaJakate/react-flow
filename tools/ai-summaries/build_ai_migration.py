"""Builds a Flyway migration from the summary files in this folder.

Each md-NNNNN.json file holds a plain-language summary, obligations and penalties
written in advance from RBI's own text, each tied to RBI paragraph numbers.

Usage: python3 build_ai_migration.py <output.sql> [code-prefix-glob | @codes.txt]
"""
import glob, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
LABEL = "Claude, written in advance from RBI's text"
PRIORITIES = {"High", "Medium", "Low"}
# Documents an editor already summarised. A file with "keepSummary": true leaves that
# summary alone and only adds AI obligations, penalty notes and what changed.
# On a fresh database Flyway runs before the seed pack renames the catalogue row
# (md-<RBI id>) to the editor's code, so both codes are matched.
KEEP_CODES = {"gov": "md-12960", "sec": "md-12951", "iracp": "md-12948", "kyc": "md-12943",
              "rbc": "md-12942", "reg": "md-12965", "ufs": "md-12961"}


def q(s):
    return "null" if s is None else "'" + str(s).replace("'", "''") + "'"


def js(v):
    return q(json.dumps(v, ensure_ascii=False)) + "::jsonb"


def check(d, f):
    code = d["code"]
    assert os.path.basename(f) == code + ".json", f
    assert re.fullmatch(r"md-\d+|nt-\d+|mc-[\w-]+|n-[\w-]+|" + "|".join(sorted(KEEP_CODES)), code), code
    assert not d.get("keepSummary") or code in KEEP_CODES, (code, "keepSummary")
    assert 3 <= len(d["summary"]) <= 8, (code, "summary")
    for s in d["summary"]:
        assert 0 < len(s) <= 500, (code, s)
    for o in d["obligations"]:
        assert o["title"] and len(o["title"]) <= 400, (code, o["title"])
        assert isinstance(o["paras"], list), (code, "paras must be a list", o["paras"])
        assert o["paras"] and len(", ".join(o["paras"])) <= 60, (code, o["paras"])
        assert o["priority"] in PRIORITIES, (code, o["priority"])
        assert o.get("quote"), (code, o["title"])
    for p in d["penalties"]:
        assert p["text"] and isinstance(p["paras"], list) and p["paras"], (code, p)


def block(d):
    code = d["code"]
    pen = [{"text": p["text"], "paras": p["paras"]} for p in d["penalties"]]
    keep = bool(d.get("keepSummary"))
    if keep:
        match = f"in ({q(code)}, {q(KEEP_CODES[code])})"
        out = [f"-- {code} (keeps the editor's summary and obligations)",
               f"update document set ai_changes = {q(d.get('whatChanged'))}, ai_penalties = {js(pen)} where code {match};",
               f"delete from obligation o using document d where o.document_id = d.id and d.code {match} and o.source = 'ai';"]
    else:
        out = [f"-- {code}",
           "update document set summary = " + js(d["summary"]) + ", summary_kind = 'ai', ai_status = 'Done', ai_at = now(),",
           f"       ai_model = {q(LABEL)}, ai_error = null, ai_changes = {q(d.get('whatChanged'))}, ai_penalties = {js(pen)}",
           f" where code = {q(code)} and not (summary_kind is null and jsonb_array_length(summary) > 0);",
           f"delete from obligation o using document d where o.document_id = d.id and d.code = {q(code)} and o.source = 'ai'",
           "   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);"]
    rows = []
    for n, o in enumerate(d["obligations"], 1):
        steps = ["Due: " + o["due"]] if o.get("due") else []
        rows.append("  (" + ", ".join([q(f"ai-{code}-{n}"), q(", ".join(o["paras"])), q(o["title"]), q(o["plain"]),
                                        q(o["quote"]), js(steps), q(o["priority"]), str(1000 + n)]) + ")")
    if rows:
        out.append("insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)")
        out.append("select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'")
        out.append("  from (values")
        out.append(",\n".join(rows))
        out.append("  ) as v(code, para, title, plain, quote, steps, priority, sort_order)")
        out.append(f"  join document d on d.code {match}" if keep else f"  join document d on d.code = {q(code)}")
        if not keep:
            out.append(" where d.summary_kind = 'ai'")
        out.append("on conflict (code) do nothing;")
    return "\n".join(out)


def main():
    target = sys.argv[1]
    pattern = sys.argv[2] if len(sys.argv) > 2 else "md-*"
    if pattern.startswith("@"):
        with open(pattern[1:], encoding="utf-8") as fh:
            codes = [c.strip() for c in fh if c.strip()]
        files = sorted(os.path.join(HERE, c + ".json") for c in codes)
    else:
        files = sorted(glob.glob(os.path.join(HERE, pattern + ".json")))
    docs = []
    for f in files:
        with open(f, encoding="utf-8") as fh:
            d = json.load(fh)
        check(d, f)
        docs.append(d)
    head = [
        "-- Plain-language summaries, obligations and penalties for " + str(len(docs)) + " RBI documents,",
        "-- written in advance from each document's text on rbi.org.in and tied to its paragraph numbers.",
        "-- They are marked as AI text. Documents an editor wrote up (summary_kind null with a summary) are left alone.",
        "-- Built by tools/ai-summaries/build_ai_migration.py; edit the JSON files there, not this file.",
        "",
    ]
    with open(target, "w", encoding="utf-8") as fh:
        fh.write("\n".join(head) + "\n\n".join(block(d) for d in docs) + "\n")
    print(f"{len(docs)} documents, {sum(len(d['obligations']) for d in docs)} obligations -> {target}")


if __name__ == "__main__":
    main()
