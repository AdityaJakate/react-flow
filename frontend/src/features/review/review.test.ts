import { expect, it } from 'vitest';
import { documentCountText, emptyQueueText, nextAfter, nextToCheck, parseRule, queueCountText, rbiTextHeading, reportBadge, reviewSourceTag, reviewedLine, reviewedSentence, ruleText } from './review';

it('tags a queue item as the register would', () => {
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'ai' })).toEqual({ kind: 'AI_UNCHECKED' });
  expect(reviewSourceTag({ reviewState: 'reviewed', reviewedBy: 'asha@x.in', reviewedAt: '2026-12-20T10:00:00Z' }))
    .toEqual({ kind: 'REVIEWED', reviewedBy: 'asha@x.in', reviewedAt: '2026-12-20T10:00:00Z' });
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'editor' })).toEqual({ kind: 'REVIEWED' });
  // The server sends the kind alone; an object is read too.
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'ai', sourceTag: 'AUTO_CHECKED' })).toEqual({ kind: 'AUTO_CHECKED' });
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'ai', sourceTag: { kind: 'AUTO_CHECKED' } })).toEqual({ kind: 'AUTO_CHECKED' });
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'ai', sourceTag: 'AI_UNCHECKED' })).toEqual({ kind: 'AI_UNCHECKED' });
  expect(reviewSourceTag({ reviewState: 'reviewed', reviewedAt: '2026-12-20T10:00:00Z', address: 'Para 5.1' }))
    .toEqual({ kind: 'REVIEWED', reviewedBy: undefined, reviewedAt: '2026-12-20T10:00:00Z', address: 'Para 5.1' });
});

it('reads the Rule box: empty for the document, an object, or says what is wrong', () => {
  expect(parseRule('  ')).toEqual({ ok: true, rule: null });
  expect(parseRule('{"attr":"entityType","in":["NBFC"]}')).toEqual({ ok: true, rule: { attr: 'entityType', in: ['NBFC'] } });
  expect(parseRule('[1]')).toMatchObject({ ok: false, error: expect.stringMatching(/^A rule is a JSON object/) });
  expect(parseRule('{attr:')).toMatchObject({ ok: false, error: expect.stringMatching(/^This isn't valid JSON/) });
  expect(ruleText(null)).toBe('');
  expect(ruleText({ a: 1 })).toBe('{\n  "a": 1\n}');
});

it('opens the next row after a review, else any other, else none', () => {
  const items = [{ code: 'a' }, { code: 'b' }, { code: 'c' }];
  expect(nextAfter(items, 'a')?.code).toBe('b');
  expect(nextAfter(items, 'c')?.code).toBe('a');
  expect(nextAfter([{ code: 'a' }], 'a')).toBeUndefined();
  expect(nextAfter(items, 'gone')).toBeUndefined();
});

it('words the headings and counts', () => {
  expect(rbiTextHeading('12')).toBe("RBI's text, para 12");
  expect(rbiTextHeading()).toBe("RBI's text");
  expect(queueCountText(1214, 'unchecked')).toBe('1,214 to check');
  expect(queueCountText(1032, 'reviewed')).toBe('1,032 reviewed');
  expect(queueCountText(12, 'unchecked', true)).toBe('12 to check with reports');
  expect(queueCountText(40, 'reviewed', true)).toBe('40 reviewed with reports');
});

it('says who reviewed a duty and when', () => {
  const at = '2026-12-12T10:00:00Z';
  expect(reviewedLine({ reviewedBy: 'asha', reviewedAt: at })).toBe('Checked by asha · 12 Dec 2026');
  expect(reviewedLine({ reviewedAt: at })).toBe('Checked by an editor · 12 Dec 2026');
  expect(reviewedLine({ source: 'editor' })).toBe('Written by an editor');
  expect(reviewedSentence({ reviewedBy: 'asha', reviewedAt: at })).toBe('Checked by asha on 12 Dec 2026.');
  expect(reviewedSentence({ reviewedAt: at })).toBe('Checked by an editor on 12 Dec 2026.');
});

it('badges new reports, and old ones as all done', () => {
  expect(reportBadge({ reportsNew: 2, reportsTotal: 3 })).toEqual({ tone: 'amber', text: '2 new reports' });
  expect(reportBadge({ reportsNew: 0, reportsTotal: 3 })).toEqual({ tone: 'neutral', text: '3 reports, all done' });
  expect(reportBadge({ reportsNew: 0, reportsTotal: 0 })).toBeUndefined();
});

it('says what an empty queue means', () => {
  expect(emptyQueueText('unchecked', false).title).toBe('Nothing left to check with these filters.');
  expect(emptyQueueText('reviewed', false).title).toBe('No reviewed duties with these filters.');
  expect(emptyQueueText('reviewed', true)).toEqual({ title: 'No duties with reports with these filters.', body: 'Turn off Only duties with reports to see the rest.' });
});

it("in a document's list, goes on to the next line still to check, wrapping round, and counts the document's duties", () => {
  const rows = [
    { code: 'a', reviewState: 'unchecked' as const },
    { code: 'b', reviewState: 'reviewed' as const },
    { code: 'c', reviewState: 'reviewed' as const, secondCheck: { state: 'pending' as const, reason: 'edit' } },
    { code: 'd', reviewState: 'unchecked' as const },
  ];
  expect(nextToCheck(rows, 'a')?.code).toBe('d');
  expect(nextToCheck(rows, 'd')?.code).toBe('a');
  expect(nextToCheck(rows, 'b')?.code).toBe('d');
  expect(nextToCheck([rows[0], rows[1]], 'a')).toBeUndefined();
  expect(nextToCheck(rows, 'far')).toBeUndefined();
  expect(documentCountText(31)).toBe('31 duties in this document');
  expect(documentCountText(1, true)).toBe('1 duty in this document with reports');
});
