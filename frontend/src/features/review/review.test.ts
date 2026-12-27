import { expect, it } from 'vitest';
import { nextAfter, parseRule, queueCountText, rbiTextHeading, reviewSourceTag, ruleText } from './review';

it('tags a queue item as the register would', () => {
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'ai' })).toEqual({ kind: 'AI_UNCHECKED' });
  expect(reviewSourceTag({ reviewState: 'reviewed', reviewedBy: 'asha@x.in', reviewedAt: '2026-12-20T10:00:00Z' }))
    .toEqual({ kind: 'REVIEWED', reviewedBy: 'asha@x.in', reviewedAt: '2026-12-20T10:00:00Z' });
  expect(reviewSourceTag({ reviewState: 'unchecked', source: 'editor' })).toEqual({ kind: 'REVIEWED' });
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
});

it('words the headings and counts', () => {
  expect(rbiTextHeading('12')).toBe("RBI's text, para 12");
  expect(rbiTextHeading()).toBe("RBI's text");
  expect(queueCountText(1214, 'unchecked')).toBe('1,214 unchecked');
  expect(queueCountText(214, 'unchecked', 3)).toBe('214 unchecked · 3 on this page with reports');
});
