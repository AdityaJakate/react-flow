import { ApiError } from '../../api/client';
import type { DocumentSummary, RbiReturn, ReturnDue } from '../../api/types';

/** The most the server takes. */
export const DUE_TEXT_MAX = 300;

export type DueFormValues = { dueText: string; documentCode: string; para: string };
export type DueFormField = keyof DueFormValues;
export type DueFormErrors = Partial<Record<DueFormField, string>>;

export const DUE_FORM_ORDER: DueFormField[] = ['dueText', 'documentCode', 'para'];
export const PARA_NOT_STORED = "That paragraph isn't stored for this document. Check the number.";

/** What the form starts with: the checked rule, else the document of the first duty that names the return. */
export function dueFormStart(r: Pick<RbiReturn, 'due' | 'duties'>): DueFormValues {
  if (r.due) return { dueText: r.due.text, documentCode: r.due.documentCode, para: r.due.para };
  return { dueText: '', documentCode: r.duties[0]?.documentCode ?? '', para: '' };
}

/** What is missing, in the words the form shows. */
export function validateDueForm(v: DueFormValues): DueFormErrors {
  const errors: DueFormErrors = {};
  if (!v.dueText.trim()) errors.dueText = 'Enter the due wording.';
  else if (v.dueText.trim().length > DUE_TEXT_MAX) errors.dueText = `Due wording must be ${DUE_TEXT_MAX} characters or fewer.`;
  if (!v.documentCode) errors.documentCode = 'Choose the document it comes from.';
  if (!v.para.trim()) errors.para = 'Enter the paragraph number.';
  return errors;
}

/** The first field with an error, for the keyboard to go to. */
export const firstBadField = (e: DueFormErrors) => DUE_FORM_ORDER.find((f) => e[f]);

/**
 * Which field a refusal from the server is about, in the form's words: a paragraph not in the stored text, a
 * document not in the library, else the wording (the server couldn't read a date from it). Undefined for other failures.
 */
export function serverFieldError(error: unknown): DueFormErrors | undefined {
  if (!(error instanceof ApiError) || error.status !== 400) return undefined;
  const m = error.message;
  if (/stored text/i.test(m)) return { para: PARA_NOT_STORED };
  if (/^Paragraph/i.test(m)) return { para: m };
  if (/not in the library/i.test(m)) return { documentCode: m };
  return { dueText: m };
}

/** "Saved. We read it as: Every quarter, within 15 days of its end. In the calendar: yes." */
export function savedText(due: Pick<ReturnDue, 'words' | 'inCalendar'>): string {
  return `Saved. We read it as: ${due.words.replace(/\.$/, '')}. In the calendar: ${due.inCalendar ? 'yes' : 'no, it has no set day'}.`;
}

/** The documents a due date can come from: those in force now or later, by short title, plus the one already chosen. */
export function dueDocuments(docs: DocumentSummary[], chosen?: string): DocumentSummary[] {
  return docs.filter((d) => (d.live && d.statusKind !== 'DRAFT') || d.code === chosen)
    .sort((a, b) => (a.shortTitle ?? a.title).localeCompare(b.shortTitle ?? b.title));
}

/** "priya, 24 Dec 2026", or "Not yet". */
export const checkedByText = (due: Pick<ReturnDue, 'checkedBy' | 'checkedAt'> | undefined, fmt: (iso: string) => string) =>
  (due ? `${due.checkedBy.split('@')[0]}, ${fmt(due.checkedAt)}` : 'Not yet');
