import { afterEach, expect, it } from 'vitest';
import termsDoc from '../../../../docs/terms-of-use.md?raw';
import { FULL_TERMS, SHORT_TERMS, TERMS_DRAFT_NOTE, TERMS_INTRO, TERMS_VERSION, boldParts, markTermsSeen, termsSeen } from './terms';

afterEach(() => localStorage.clear());

it('remembers that this version of the short terms was shown', () => {
  expect(termsSeen()).toBe(false);
  markTermsSeen();
  expect(termsSeen()).toBe(true);
  // A new version shows them again.
  localStorage.setItem('rbi.termsSeen', '2025-01-01');
  expect(termsSeen()).toBe(false);
});

// The words of a Markdown text, without its marks (#, >, -, **, `), on one line.
const words = (md: string) => md.replace(/^#+\s*/gm, '').replace(/^>\s*/gm, '').replace(/^\s*-\s+/gm, '')
  .replace(/\*\*|`/g, '').replace(/\s+/g, ' ').trim();
const section = (md: string, heading: string) => {
  const from = md.indexOf(`## ${heading}`);
  const next = md.indexOf('\n## ', from + 3);
  return md.slice(from + heading.length + 3, next < 0 ? undefined : next);
};

it('shows the terms of docs/terms-of-use.md word for word, at the same version', () => {
  expect(termsDoc).toContain(`Version ${TERMS_VERSION}.`);
  expect(words(section(termsDoc, 'Short version (shown in the box)'))).toBe(SHORT_TERMS);
  const page = [TERMS_INTRO, TERMS_DRAFT_NOTE, ...FULL_TERMS.flatMap((s) => [s.heading, ...s.blocks.flatMap((b) => (typeof b === 'string' ? [b] : b.list))])];
  const doc = words(termsDoc.slice(termsDoc.indexOf('\n') + 1).replace(/## Short version \(shown in the box\)[\s\S]*?(?=\n## 1\.)/, ''));
  expect(words(page.join(' '))).toBe(doc);
});

it('shows the bold words in bold', () => {
  expect(boldParts("Where it differs, **RBI's text prevails**. Read it.")).toEqual([
    { text: 'Where it differs, ', bold: false }, { text: "RBI's text prevails", bold: true }, { text: '. Read it.', bold: false },
  ]);
});
