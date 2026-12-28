/** The terms' version; a new version shows the short terms once more. Sent with the weekly email sign-up. */
export const TERMS_VERSION = '2026-12-28';
export const TERMS_PATH = '/terms';
const SEEN_KEY = 'rbi.termsSeen';

/** The short terms, shown once at the first export and at the weekly email sign-up. */
export const SHORT_TERMS = [
  "RBI Simplify is a reading aid. RBI's own text prevails over anything written here.",
  'You decide which duties apply to your entity and what to do about them. This is not legal advice.',
  'If something looks wrong, tell us with Looks wrong on the duty: an editor checks every report.',
  'RBI Simplify is independent of the Reserve Bank of India.',
];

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

/** The full terms page, in sections. `[AMOUNT]` is a placeholder the owner sets before launch. */
export const FULL_TERMS: { heading: string; paras: string[] }[] = [
  { heading: 'What RBI Simplify is', paras: [
    "RBI Simplify helps you read the Reserve Bank of India's circulars, directions and notifications. It shows RBI's text with plain-language duties, dates and summaries next to it.",
    'Some of these were written by AI. Each duty says whether it is an AI draft, passed automatic checks, or was checked by an editor.',
  ] },
  { heading: "RBI's text prevails", paras: [
    "Where anything on this site differs from RBI's own text, RBI's text is right. When in doubt, read RBI's own page.",
  ] },
  { heading: 'You decide what applies', paras: [
    'Whether a duty applies to your entity, and what you do about it, is your decision. RBI Simplify is a reading aid, not legal or compliance advice.',
  ] },
  { heading: 'Corrections', paras: [
    'If something looks wrong, press Looks wrong on the duty. You get a link to follow your report: Received, Being checked, Fixed or No change, with the reason.',
    'If you give an email address, we use it only to reply about that report, and delete it 90 days after the report is closed.',
  ] },
  { heading: 'Liability', paras: [
    'RBI Simplify is provided as it is. Our total liability to you for any claim about it is limited to [AMOUNT].',
  ] },
  { heading: 'Independence', paras: [
    'RBI Simplify is independent of the Reserve Bank of India. RBI does not endorse or check it.',
  ] },
];
