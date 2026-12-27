import { EMAIL_MAX, isEmailShape } from '../digest/digest';

export const MESSAGE_MIN = 10;
export const MESSAGE_MAX = 2000;
/** From here on, screen readers hear the count. */
export const MESSAGE_WARN = 1900;

export type ReportFields = { message: string; contact: string };
export type ReportErrors = Partial<Record<keyof ReportFields, string>>;

/** What is wrong with a report before it is sent; empty when it can go. */
export function validateReport({ message, contact }: ReportFields): ReportErrors {
  const errors: ReportErrors = {};
  const m = message.trim();
  if (m.length < MESSAGE_MIN) errors.message = 'Write at least 10 characters.';
  else if (m.length > MESSAGE_MAX) errors.message = 'Keep it under 2,000 characters.';
  const c = contact.trim();
  if (c && (c.length > EMAIL_MAX || !isEmailShape(c))) errors.contact = 'Enter an email address, or leave this empty.';
  return errors;
}

/** "120 of 2,000". */
export const counterText = (length: number) => `${length.toLocaleString('en-IN')} of ${MESSAGE_MAX.toLocaleString('en-IN')}`;
