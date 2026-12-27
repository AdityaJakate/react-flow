import { expect, it } from 'vitest';
import { dutiesShown, dutyLink, footnoteText, returnsSubtitle } from './returns';

const duty = (code: string) => ({ code, title: `Duty ${code}`, documentCode: 'md 1', documentTitle: 'KYC' });

it('names the entity type in the subtitle, or every group', () => {
  expect(returnsSubtitle('NBFC')).toBe('Returns RBI lists for NBFCs, with the duties here that name each one.');
  expect(returnsSubtitle()).toBe('Returns RBI lists for every entity group, with the duties here that name each one.');
});

it('links a duty to its card on the document', () => {
  expect(dutyLink(duty('o 1'))).toBe('/documents/md%201?tab=obligations#ob-o%201');
});

it('shows two duties and counts the rest', () => {
  expect(dutiesShown([duty('a'), duty('b'), duty('c'), duty('d'), duty('e')])).toMatchObject({ more: 3 });
  expect(dutiesShown([duty('a')])).toMatchObject({ more: 0 });
});

it("explains RBI's footnote marks in RBI's words", () => {
  expect(footnoteText('@')).toBe('RBI: Master Directions will be issued soon.');
  expect(footnoteText(undefined)).toBeUndefined();
});
