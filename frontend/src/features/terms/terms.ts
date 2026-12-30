/** The terms' version; a new version shows the short terms once more. Sent with the weekly email sign-up. */
export const TERMS_VERSION = '2026-12-28';
export const TERMS_PATH = '/terms';
const SEEN_KEY = 'rbi.termsSeen';

/**
 * The short terms, shown once at the first export and at the weekly email sign-up: the "Short version" of
 * docs/terms-of-use.md, word for word.
 */
export const SHORT_TERMS = "RBI Simplify is a reading aid. RBI's own text always prevails, and you decide what applies to you. Lines are labelled by "
  + 'how far they were checked. Tell us when something looks wrong. We are independent of the Reserve Bank of India.';

/** The version this browser has shown, or undefined. Works, without remembering, where storage is blocked. */
function seenVersion(): string | undefined {
  try { return window.localStorage.getItem(SEEN_KEY) ?? undefined; } catch { return undefined; }
}

/** The current short terms have been shown in this browser. */
export const termsSeen = () => seenVersion() === TERMS_VERSION;

/** Remembers that the current short terms were shown. */
export function markTermsSeen() {
  try { window.localStorage.setItem(SEEN_KEY, TERMS_VERSION); } catch { /* shown again next visit */ }
}

/** A paragraph, or a list of points. `**words**` are shown in bold, as in docs/terms-of-use.md. */
export type TermsBlock = string | { list: string[] };

/** What the page says above the sections: the version, and that the text is a draft until the owner sets [AMOUNT]. */
export const TERMS_INTRO = `Version ${TERMS_VERSION}. Shown once, at your first export and when you sign up for the weekly email. The short version is in `
  + 'the box; this page is the whole text.';
export const TERMS_DRAFT_NOTE = "Draft for the owner's review before publishing: [AMOUNT] below is a placeholder to be set. This text is not legal advice.";

/**
 * The full terms, section by section, word for word from docs/terms-of-use.md (a test compares them). `[AMOUNT]` is a
 * placeholder the owner sets before launch.
 */
export const FULL_TERMS: { heading: string; blocks: TermsBlock[] }[] = [
  { heading: '1. A reading aid, not the rules', blocks: [
    'RBI Simplify helps you read Reserve Bank of India (RBI) directions, circulars and notifications: plain summaries, a register '
      + 'of duties, due dates and links to the paragraphs they come from. It does not replace RBI\'s text. Where anything here differs '
      + "from RBI's published text, **RBI's text prevails**. Always read the cited paragraph before you act.",
  ] },
  { heading: '2. How lines are labelled', blocks: [
    'Every duty carries a label that says how far it was checked:',
    { list: [
      '**AI draft · not checked**: written by an AI model from RBI\'s text; no check has passed it. AI drafts are never exported, '
        + 'put in calendar files or sent in the weekly email.',
      '**Passed automatic checks · not read by a person**: our rules found the exact sentence, the figures and the meaning '
        + 'words, but nobody has read it.',
      '**Edited, second check pending** / **Checked once, second check pending**: an editor\'s verdict waits for a second editor.',
      '**Checked by an editor**: an editor compared it with RBI\'s text on the date shown.',
    ] },
    "A label is about the line's wording against RBI's text. It is not advice that the duty applies to you.",
  ] },
  { heading: '3. You decide what applies to you', blocks: [
    "Who a duty covers depends on your entity type, size, licences and activities, and on facts we don't know. The register's "
      + 'filters are a starting point. **You, and your compliance officer or adviser, decide which duties apply to you and how to '
      + 'meet them.** Nothing here is legal, regulatory or professional advice.',
  ] },
  { heading: '4. Corrections', blocks: [
    'Use **Looks wrong** on any duty to tell us about a wrong date, the wrong entities, a changed meaning or a missing duty. You '
      + 'get a private link to follow the report: received, being checked, fixed, or checked with no change. If you leave an email '
      + 'or phone number, we use it only to reply about that report, and delete it 90 days after the report is closed. Every change '
      + 'to the register is kept in its change log.',
  ] },
  { heading: '5. Our liability', blocks: [
    "We take care to keep the register accurate, but RBI's text can change and a line can be wrong. To the extent the law "
      + "allows, we are not liable for any loss arising from reliance on RBI Simplify instead of RBI's text, and our total liability "
      + 'for any claim is limited to **[AMOUNT]**. Nothing in these terms limits liability that the law does not allow to be '
      + 'limited.',
  ] },
  { heading: '6. Independent of RBI', blocks: [
    'RBI Simplify is an independent site. It is not affiliated with, endorsed by or speaking for the Reserve Bank of India. '
      + "RBI's documents are linked from rbi.org.in, which remains the official source.",
  ] },
  { heading: '7. Changes to these terms', blocks: [
    'When these terms change, the version at the top changes and you are shown the short version again.',
  ] },
];

/** A line split at its `**bold**` parts, for the page to show. */
export function boldParts(text: string): { text: string; bold: boolean }[] {
  return text.split(/(\*\*[^*]+\*\*)/).filter(Boolean)
    .map((t) => (t.startsWith('**') && t.endsWith('**') ? { text: t.slice(2, -2), bold: true } : { text: t, bold: false }));
}
