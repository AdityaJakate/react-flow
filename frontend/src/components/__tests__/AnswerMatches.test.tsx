import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AnswerMatches, answerLine, answerMatches } from '../AnswerMatches';
import { documentSummary, matchReason } from '../../test/fixtures';

const entity = matchReason({ attr: 'entityType', question: 'Entity type', yourAnswer: 'NBFC', ruleNeeds: 'NBFC' });
const gold = documentSummary({ code: 'g', title: 'Gold loans', match: 'applies', matchReasons: [entity, matchReason()] });
const digital = documentSummary({ code: 'd', title: 'Digital lending', applies: false, match: 'not_matched',
  matchReasons: [matchReason({ yourAnswer: 'Gold loans', ruleNeeds: 'Includes: Digital lending', met: false })] });
const everyone = documentSummary({ code: 'e', title: 'KYC', match: 'applies', matchReasons: [entity] });

it('words what each document matched on, or the first answer that missed', () => {
  expect(answerLine(gold)).toBe('Matched on: What you do, Gold loans.');
  expect(answerLine(digital)).toBe('What you do: you answered Gold loans. The rule needs Includes: Digital lending.');
  expect(answerLine(documentSummary({ match: 'not_matched', applies: false, reason: 'Editor note' }))).toBe('Editor note');
});

it('lists only documents your answers decide, matches first', () => {
  expect(answerMatches([digital, everyone, gold]).map((d) => d.code)).toEqual(['g', 'd']);
});

it('leaves out documents for another entity type, even when their rule asks something you answered', () => {
  const bank = documentSummary({ code: 'b', applies: false, match: 'not_matched', matchReasons: [
    matchReason({ attr: 'entityType', question: 'Entity type', yourAnswer: 'NBFC', ruleNeeds: 'Bank', met: false }),
    matchReason({ attr: 'layer', question: 'Layer', yourAnswer: 'Base Layer', ruleNeeds: 'Upper Layer', met: false })] });
  // "Any of": the bank branch failed, the NBFC branch matched the type but not the activity: your answers decide it.
  const either = documentSummary({ code: 'x', applies: false, match: 'not_matched', matchReasons: [
    matchReason({ attr: 'entityType', question: 'Entity type', yourAnswer: 'NBFC', ruleNeeds: 'Bank', met: false }),
    entity, matchReason({ ruleNeeds: 'Includes: Digital lending', met: false })] });
  expect(answerMatches([bank, either, gold]).map((d) => d.code)).toEqual(['g', 'x']);
});

it('shows the first ten and the rest on request', () => {
  const many = Array.from({ length: 12 }, (_, i) => ({ ...gold, code: `g${i}`, title: `Doc ${i}` }));
  render(<MemoryRouter><AnswerMatches documents={many} /></MemoryRouter>);
  expect(screen.getByRole('heading', { name: /What your answers match/ })).toHaveTextContent('12');
  expect(screen.getAllByRole('listitem')).toHaveLength(10);
  fireEvent.click(screen.getByRole('button', { name: 'Show all 12' }));
  expect(screen.getAllByRole('listitem')).toHaveLength(12);
  expect(screen.getByRole('link', { name: 'Doc 0' })).toHaveAttribute('href', '/documents/g0');
});

it('says so when no document depends on the answers', () => {
  render(<MemoryRouter><AnswerMatches documents={[everyone]} /></MemoryRouter>);
  expect(screen.getByText(/None of the loaded documents depends on these answers/)).toBeInTheDocument();
});
