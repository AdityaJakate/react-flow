import { expect, it } from 'vitest';
import { ApiError } from '../../api/client';
import { obligation } from '../../test/fixtures';
import { exportErrorText, exportFilename, exportPath, exportRowCount } from './export';

const profile = { entityType: 'NBFC', layer: 'Middle Layer' };

it('sends the answers for Applies to me and none for All', () => {
  const mine = exportPath('csv', { profile, scope: 'mine' });
  expect(mine).toBe(`/api/export/register.csv?profile=${encodeURIComponent(JSON.stringify(profile))}&scope=mine&includeUncheckedAi=false`);
  // AI drafts are never asked for, so older servers leave them out too.
  expect(exportPath('ics', { profile, scope: 'all' })).toBe('/api/export/calendar.ics?scope=all&includeUncheckedAi=false');
  // Without answers, "mine" can't be asked for.
  expect(exportPath('csv', { scope: 'mine' })).toBe('/api/export/register.csv?scope=all&includeUncheckedAi=false');
});

it('names the file by its kind and the day', () => {
  expect(exportFilename('csv', new Date(2026, 11, 26))).toBe('rbi-simplify-register-2026-12-26.csv');
  expect(exportFilename('ics', new Date(2026, 11, 26))).toBe('rbi-simplify-dates-2026-12-26.ics');
});

it('counts every duty but AI drafts; one that passed the automatic checks goes in', () => {
  const rows = [obligation(), obligation({ code: 'b', sourceTag: { kind: 'AI_UNCHECKED' } }), obligation({ code: 'c', sourceTag: { kind: 'AUTO_CHECKED' } })];
  expect(exportRowCount(rows)).toBe(2);
});

it('says to wait after too many downloads', () => {
  expect(exportErrorText(new ApiError(429, ''))).toBe('Too many downloads in a short time. Try again in a minute.');
  expect(exportErrorText(new ApiError(500, ''))).toBe("Couldn't make the file. Try again.");
});
