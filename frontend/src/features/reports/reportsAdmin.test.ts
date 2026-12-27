import { expect, it } from 'vitest';
import { badgeCount, reportViewOptions, reportsCountText, reviewLink } from './reportsAdmin';

const counts = { new: 1, done: 1031 };

it('counts each view in words', () => {
  expect(reportsCountText('new', counts)).toBe('1 new report');
  expect(reportsCountText('done', counts)).toBe('1,031 done reports');
  expect(reportsCountText('all', counts)).toBe('1,032 reports');
  expect(reportViewOptions(counts).map((o) => o.label)).toEqual(['New (1)', 'Done (1,031)', 'All (1,032)']);
});

it('links to the duty on the review screen, under Reviewed when it is reviewed', () => {
  expect(reviewLink({ obligationCode: 'a b', reviewed: false })).toBe('/admin/review?ob=a+b');
  expect(reviewLink({ obligationCode: 'x', reviewed: true })).toBe('/admin/review?ob=x&state=reviewed');
});

it('caps the badge at 99+', () => {
  expect([0, 99, 100].map(badgeCount)).toEqual(['0', '99', '99+']);
});
