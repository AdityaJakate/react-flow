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

it('reads both kinds of server: four statuses with labels, or new and done', async () => {
  const { contactShown, deleteAfterText, hasProgress, statusBadge, typeText } = await import('./reportsAdmin');
  expect(statusBadge({ status: 'being_checked' })).toEqual({ tone: 'blue', text: 'Being checked' });
  expect(statusBadge({ status: 'no_change', statusLabel: 'Checked, no change' }).text).toBe('Checked, no change');
  expect(statusBadge({ status: 'new' })).toEqual({ tone: 'amber', text: 'New' });
  expect(statusBadge({ status: 'done' })).toEqual({ tone: 'green', text: 'Done' });
  expect(hasProgress({ status: 'fixed' })).toBe(true);
  expect(hasProgress({ status: 'done' })).toBe(false);
  expect(typeText({ type: 'missing_duty' })).toBe('A duty is missing');
  expect(typeText({ type: 'missing_duty', typeLabel: 'A duty is missing!' })).toBe('A duty is missing!');
  expect(typeText({})).toBeUndefined();
  expect(contactShown({ contactMasked: 'a***@gmail.com', hasContact: true })).toBe('a***@gmail.com');
  expect(contactShown({ contact: 'a@x.in' })).toBe('a@x.in');
  expect(contactShown({ hasContact: false, contactMasked: null })).toBeUndefined();
  expect(deleteAfterText('2027-03-28')).toBe('Contact deleted on 28 Mar 2027');
});
