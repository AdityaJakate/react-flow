import { expect, it } from 'vitest';
import { ApiError } from '../../api/client';
import { documentSummary } from '../../test/fixtures';
import { PARA_NOT_STORED, checkedByText, dueDocuments, dueFormStart, firstBadField, savedText, serverFieldError, validateDueForm } from './dueForm';

const due = { kind: 'fixed' as const, text: 'by September 30', para: '7', documentCode: 'md-9', documentTitle: 'D', words: 'Due 30 Sep 2027',
  inCalendar: true, checkedBy: 'priya@x.in', checkedAt: '2026-12-24T10:00:00Z' };

it('starts from the checked rule, else the first linked duty’s document', () => {
  expect(dueFormStart({ due, duties: [] })).toEqual({ dueText: 'by September 30', documentCode: 'md-9', para: '7' });
  expect(dueFormStart({ duties: [{ code: 'o', title: 't', documentCode: 'md-1', documentTitle: 'D' }] })).toEqual({ dueText: '', documentCode: 'md-1', para: '' });
  expect(dueFormStart({ duties: [] }).documentCode).toBe('');
});

it('says what is missing, in order', () => {
  const e = validateDueForm({ dueText: ' ', documentCode: '', para: '' });
  expect(e).toEqual({ dueText: 'Enter the due wording.', documentCode: 'Choose the document it comes from.', para: 'Enter the paragraph number.' });
  expect(firstBadField(e)).toBe('dueText');
  expect(firstBadField(validateDueForm({ dueText: 'x', documentCode: 'd', para: '' }))).toBe('para');
  expect(validateDueForm({ dueText: 'x'.repeat(301), documentCode: 'd', para: '1' }).dueText).toMatch(/300 characters/);
});

it("ties the server's refusals to their fields", () => {
  expect(serverFieldError(new ApiError(400, "Paragraph 12 is not in md-1's stored text."))).toEqual({ para: PARA_NOT_STORED });
  expect(serverFieldError(new ApiError(400, 'Document xyz is not in the library.'))).toEqual({ documentCode: 'Document xyz is not in the library.' });
  expect(serverFieldError(new ApiError(400, "We couldn't read when it is due from these words."))).toEqual({ dueText: "We couldn't read when it is due from these words." });
  expect(serverFieldError(new ApiError(500, 'x'))).toBeUndefined();
  expect(serverFieldError(new Error('x'))).toBeUndefined();
});

it('says how the server read the wording and whether it goes in the calendar', () => {
  expect(savedText({ words: 'Every quarter, within 15 days of its end', inCalendar: true }))
    .toBe('Saved. We read it as: Every quarter, within 15 days of its end. In the calendar: yes.');
  expect(savedText({ words: 'Within 7 days of the end of the month.', inCalendar: false }))
    .toBe('Saved. We read it as: Within 7 days of the end of the month. In the calendar: no, it has no set day.');
});

it('offers documents in force, by short title, keeping the chosen one', () => {
  const docs = [documentSummary({ code: 'b', title: 'B rules' }), documentSummary({ code: 'a', title: 'A rules' }),
    documentSummary({ code: 'w', title: 'Withdrawn', live: false, statusKind: 'WITHDRAWN' }), documentSummary({ code: 'dr', title: 'Draft', statusKind: 'DRAFT', live: false })];
  expect(dueDocuments(docs).map((d) => d.code)).toEqual(['a', 'b']);
  expect(dueDocuments(docs, 'w').map((d) => d.code)).toEqual(['a', 'b', 'w']);
});

it('names who checked it, without their email domain', () => {
  expect(checkedByText(due, () => '24 Dec 2026')).toBe('priya, 24 Dec 2026');
  expect(checkedByText(undefined, () => '')).toBe('Not yet');
});
