"""Prints the two VALUES lists that V36__document_status_dates.sql uses for RBI's master circulars.

mc-verify.tsv is the check of every master circular against RBI's own pages, made on 26 Dec 2026
(columns: code, rbi_id, ref_no, verdict, instrument, evidence). Paste the output into the migration
only when writing a new migration: V36 itself is never edited once applied.
"""
import csv
import os

HERE = os.path.dirname(os.path.abspath(__file__))


def values(codes):
    lines = []
    for i in range(0, len(codes), 6):
        lines.append('  ' + ', '.join(f"('{c}')" for c in codes[i:i + 6]))
    return ',\n'.join(lines)


with open(os.path.join(HERE, 'mc-verify.tsv'), newline='', encoding='utf-8') as f:
    rows = list(csv.DictReader(f, delimiter='\t'))

withdrawn = [r['code'] for r in rows if r['verdict'] == 'withdrawn_by_annex']
superseded = [r['code'] for r in rows if r['verdict'] == 'superseded_by_newer_mc']
print(f'-- withdrawn_by_annex: {len(withdrawn)}')
print(values(withdrawn))
print(f'-- superseded_by_newer_mc: {len(superseded)}')
print(values(superseded))
