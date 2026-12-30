import type { ReportProgress, ReportType } from '../../api/types';
import { EMAIL_MAX, isEmailShape } from '../digest/digest';

export const MESSAGE_MAX = 2000;
/** From here on, screen readers hear the count. */
export const MESSAGE_WARN = 1900;
/** What older servers need at least, so a report with few words of its own still gets there. */
const SERVER_MIN = 10;

/** What a reader can say looks wrong, in the order the form lists them, with a sentence for older servers. */
export const REPORT_TYPES: { value: ReportType; label: string; sentence: string }[] = [
  { value: 'date_or_deadline', label: 'The date or deadline', sentence: 'The date or deadline looks wrong.' },
  { value: 'who_it_covers', label: 'Who it covers', sentence: 'Who it covers looks wrong.' },
  { value: 'meaning_changed', label: "The meaning changed from RBI's words", sentence: "The meaning changed from RBI's words." },
  { value: 'missing_duty', label: 'A duty is missing', sentence: 'A duty is missing.' },
  { value: 'other', label: 'Something else', sentence: 'Something else looks wrong.' },
];

export const reportTypeLabel = (t?: ReportType | string) => REPORT_TYPES.find((x) => x.value === t)?.label ?? 'Not given';

export const CONFIDENTIAL_WARNING = "Please don't paste confidential information about your entity or customers.";
/** The DPDP Act notice under the email box, word for word. */
export const CONTACT_NOTICE = 'We use your email only to reply about this report, and delete it 90 days after the report is closed.';
export const TRACKING_LINE = 'After sending you get a link to follow it: Received, Being checked, Fixed or No change, with the reason.';

export type ReportFields = { type?: ReportType; message: string; contact: string };
export type ReportErrors = Partial<Record<keyof ReportFields, string>>;

/** What is wrong with a report before it is sent; empty when it can go. The words are optional; the kind is not. */
export function validateReport({ type, message, contact }: ReportFields): ReportErrors {
  const errors: ReportErrors = {};
  if (!type) errors.type = 'Pick what looks wrong.';
  if (message.trim().length > MESSAGE_MAX) errors.message = 'Keep it under 2,000 characters.';
  const c = contact.trim();
  if (c && (c.length > EMAIL_MAX || !isEmailShape(c))) errors.contact = 'Enter an email address, or leave this empty.';
  return errors;
}

/**
 * The message to send: the reader's words, opened with the kind's sentence when they are short or empty, so an older
 * server (which reads only the message, and wants 10 characters) still learns what looks wrong.
 */
export function messageToSend(type: ReportType, message: string): string {
  const words = message.trim();
  if (words.length >= SERVER_MIN) return words;
  const sentence = REPORT_TYPES.find((x) => x.value === type)?.sentence ?? 'Something looks wrong.';
  return words ? `${sentence} ${words}` : sentence;
}

/** "120 of 2,000". */
export const counterText = (length: number) => `${length.toLocaleString('en-IN')} of ${MESSAGE_MAX.toLocaleString('en-IN')}`;

/** The reader's tracking page for a report. */
export const trackingPath = (token: string) => `/reports/${encodeURIComponent(token)}`;

/** Where a report is, in the reader's words, in order. */
export const PROGRESS: { value: ReportProgress; label: string; line: string }[] = [
  { value: 'received', label: 'Received', line: 'We have your report. An editor will check it.' },
  { value: 'being_checked', label: 'Being checked', line: "An editor is checking the duty against RBI's text." },
  { value: 'fixed', label: 'Fixed', line: 'An editor changed the duty.' },
  { value: 'no_change', label: 'No change', line: 'An editor checked the duty and kept it as it was.' },
];

export const progressLabel = (s?: ReportProgress | string) => PROGRESS.find((x) => x.value === s)?.label ?? 'Received';
export const isClosed = (s?: ReportProgress | string) => s === 'fixed' || s === 'no_change';

export type ProgressStep = { key: string; label: string; done: boolean; current: boolean; line?: string };

/**
 * The tracking page's three steps: Received, Being checked, then Fixed or No change (named once the report is closed).
 * An unknown status reads as Received.
 */
export function progressSteps(status?: ReportProgress | string): ProgressStep[] {
  const s = PROGRESS.some((p) => p.value === status) ? (status as ReportProgress) : 'received';
  const rank = s === 'received' ? 0 : s === 'being_checked' ? 1 : 2;
  const end = PROGRESS.find((p) => p.value === s && isClosed(s));
  const steps = [PROGRESS[0], PROGRESS[1], end ?? { value: 'closed', label: 'Fixed or No change', line: undefined }];
  return steps.map((p, i) => ({ key: p.value, label: p.label, done: i <= rank, current: i === rank, line: i === rank ? p.line : undefined }));
}
