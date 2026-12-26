import { screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi, type DigestAdmin } from '../../api/admin';
import { renderPage } from '../../test/render';
import { DigestAdminCard, countsText, lastRunText } from './DigestAdminCard';

const gate = { met: false, reasons: [], line: 'This register is still being checked: 55.7% of duties have no due date yet.' };
const admin = (d: Partial<DigestAdmin> = {}): DigestAdmin => ({
  available: true, mailConfigured: true, enabled: true, missing: [], cron: '0 0 8 * * MON', zone: 'Asia/Kolkata',
  counts: { pending: 4, active: 31, unsubscribed: 2 }, gate, ...d,
});

afterEach(() => vi.restoreAllMocks());

it('words the counts and the last run', () => {
  expect(countsText({ pending: 4, active: 31, unsubscribed: 2 })).toBe('Waiting to confirm 4 · On 31 · Stopped 2');
  expect(lastRunText({ ranAt: '2026-12-22T02:30:00Z', outcome: 'sent', sent: 12, nothingNew: 19, failed: 0, pendingDeleted: 0, unsubscribedDeleted: 0 }))
    .toBe('Last run 22 Dec 2026: sent 12, skipped 19 (nothing new)');
});

it('says why a run sent nothing, and what is missing to set it up', async () => {
  vi.spyOn(adminApi, 'digest').mockResolvedValue(admin({
    available: false, missing: ['MAIL_HOST', 'MAIL_FROM'],
    lastRun: { ranAt: '2026-12-22T02:30:00Z', outcome: 'gate_unmet', reason: gate.line, sent: 0, nothingNew: 0, failed: 0, pendingDeleted: 1, unsubscribedDeleted: 0 },
  }));
  renderPage(<DigestAdminCard />);
  expect(await screen.findByText('Not set up here. Missing: MAIL_HOST, MAIL_FROM.')).toBeInTheDocument();
  expect(screen.getByText(`Not sent: ${gate.line}`)).toHaveClass('banner');
  expect(screen.getByText('Waiting to confirm 4 · On 31 · Stopped 2')).toBeInTheDocument();
});
