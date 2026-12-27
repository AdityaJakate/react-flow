import { expect, it } from 'vitest';
import { audience, entityRowsInOrder, periodLabel } from './audience';

it('words the page for everyone, one entity type, or readers with none', () => {
  expect(audience()).toMatchObject({ mostRead: 'Most read', empty: 'Nobody opened a document in this period.' });
  expect(audience().note).toBeUndefined();
  expect(audience('NBFC', 'NBFC')).toMatchObject({
    note: 'Counts only readers who picked NBFC on this site.', mostRead: 'Most read by NBFC readers',
    empty: 'No NBFC reader opened a document in this period.', showDocuments: 'Show documents read by NBFC readers',
  });
  expect(audience('none')).toMatchObject({ note: "Counts only readers who haven't picked an entity type.", mostRead: "Most read by readers who haven't picked a type" });
});

it('names the periods and puts readers with no type last', () => {
  expect([1, 7, 30, 90, 365, 0].map(periodLabel)).toEqual(['Today', '7 days', '30 days', '90 days', '1 year', 'All time']);
  const row = (entityType: string | null) => ({ entityType, name: String(entityType), people: [], opens: [], rbiClicks: [] });
  expect(entityRowsInOrder([row(null), row('NBFC'), row('SCB')]).map((r) => r.entityType)).toEqual(['NBFC', 'SCB', null]);
});
