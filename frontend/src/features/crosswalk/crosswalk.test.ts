import { expect, it } from 'vitest';
import type { CrosswalkSourceSummary } from '../../api/types';
import { destinationTag, foundText, paraText, searchable, searchedLine, sourceLine } from './crosswalk';

const sources: CrosswalkSourceSummary[] = [
  { source: 'md_annex', sourceLabel: 'RBI text', rows: 0 },
  { source: 'withdrawn_list', sourceLabel: "RBI's list of withdrawn circulars", rows: 140, url: 'https://rbi.example/list', readOn: '2026-12-26' },
  { source: 'editor', sourceLabel: 'Our mapping', rows: 0 },
];

it('searches from two characters', () => {
  expect(searchable(' a ')).toBe(false);
  expect(searchable('kyc')).toBe(true);
});

it('counts what was found, and says when the list is cut', () => {
  expect(foundText(1, 1)).toBe('1 circular found');
  expect(foundText(8, 8)).toBe('8 circulars found');
  expect(foundText(120, 50)).toBe('Showing the first 50 of 120 circulars found');
});

it('says what is loaded, from which list and when', () => {
  expect(searchedLine(sources)).toBe("Search 140 old circulars from RBI's own lists, read on 26 Dec 2026.");
  expect(searchedLine(sources.map((s) => ({ ...s, rows: 0 })))).toBe('No old circulars are loaded here yet.');
  expect(sourceLine(sources[1])).toBe("RBI's list of withdrawn circulars: 140 rows loaded, read 26 Dec 2026");
});

it('tags a destination from RBI text or our mapping, and none for list-only rows', () => {
  expect(destinationTag({ source: 'md_annex' })).toEqual({ kind: 'RBI_TEXT' });
  expect(destinationTag({ source: 'editor' })).toEqual({ kind: 'OUR_MAPPING' });
  expect(destinationTag({ source: 'withdrawn_list' })).toBeUndefined();
  expect(paraText({ toPara: '3' })).toBe('Para 3');
  expect(paraText({})).toBe("Paragraph not named in RBI's list");
});
