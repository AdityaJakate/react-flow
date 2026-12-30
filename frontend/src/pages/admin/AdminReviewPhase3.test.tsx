import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError, api } from '../../api/client';
import { adminApi, type ReviewItem } from '../../api/admin';
import { renderPage } from '../../test/render';
import { reviewItem } from '../../test/reviewFixtures';
import { AdminReviewPage } from './AdminReviewPage';

// Shapes as the server sends them (phase3-api.md, backend B): addresses in reader form, carve-outs with kind and line.
const BOARD = { term: 'Board', address: 'Ch I, 3(1)(iv)', text: '(iv) "Board" means the Board of Directors of the NBFC;' };
let item: ReviewItem;

beforeEach(() => {
  item = reviewItem({
    code: 'a', title: 'Board approves the policy', address: 'Ch IV, 2(1)(b)', para: 'IV/2', textStored: true, terms: [BOARD],
    clause: { label: '(1)(b)', start: 0, end: 20 },
    paragraphs: [{ no: '2', chapter: 'Chapter IV', text: 'The policy shall be approved by the Board of every NBFC.' }],
  });
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [] });
  vi.spyOn(adminApi, 'documents').mockResolvedValue([]);
  vi.spyOn(adminApi, 'reviewQueue').mockImplementation(async () => ({ items: [item], page: 0, size: 20, total: 1 }));
  vi.spyOn(adminApi, 'reviewItem').mockImplementation(async () => item);
  vi.spyOn(adminApi, 'me').mockResolvedValue({ signedIn: true, username: 'asha' });
  vi.spyOn(adminApi, 'secondChecks').mockResolvedValue({ items: [], page: 0, size: 1, total: 0 });
  vi.spyOn(adminApi, 'reports').mockResolvedValue({ items: [], page: 0, size: 1, total: 0, counts: { new: 0, done: 0 } });
  vi.spyOn(adminApi, 'reviewReasons').mockRejectedValue(new ApiError(404, 'Not found'));
  vi.spyOn(adminApi, 'history').mockResolvedValue({ code: 'a', items: [] });
  vi.spyOn(adminApi, 'reportsFor').mockResolvedValue([]);
});
afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });

const open = () => renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });

it('shows the clause address in reader form', async () => {
  open();
  expect(await screen.findByText('Ch IV, 2(1)(b)', { selector: 'strong' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 2, name: /Board approves the policy/ }).parentElement).toHaveTextContent('KYC Directions · Ch IV, 2(1)(b)');
});

it('makes defined terms in RBI\'s text buttons with their definition, and lists what the duty depends on', async () => {
  open();
  const terms = await screen.findAllByRole('button', { name: "Board: show RBI's definition" });
  // Once in RBI's paragraph, once in the "Depends on" list.
  expect(terms).toHaveLength(2);
  expect(terms[0].closest('.para-text')).toHaveTextContent('The policy shall be approved by the Board of every NBFC.');
  fireEvent.click(terms[0]);
  const definition = screen.getByRole('group', { name: 'Definition of Board' });
  expect(definition).toHaveTextContent("RBI's definition, Ch I, 3(1)(iv)");
  expect(definition).toHaveTextContent('"Board" means the Board of Directors of the NBFC;');
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(terms[0]).toHaveFocus();
  expect(screen.getByRole('list', { name: 'Defined terms this duty depends on' })).toHaveTextContent('Board');
});

it('says why a checked duty went back to check when RBI\'s text or a definition changed', async () => {
  item = { ...item, reopenedReason: 'amendment_applied' };
  const { unmount } = open();
  expect(await screen.findByText(/an amendment changed the text of its paragraph/)).toBeInTheDocument();
  unmount();
  item = { ...item, reopenedReason: 'definition_changed' };
  open();
  expect(await screen.findByText('Back to check: the definition of a term it uses changed.')).toBeInTheDocument();
});

it('lets an editor confirm a carve-out, which readers see as "may be narrower" until then, and gives the keyboard to the outcome', async () => {
  item = { ...item, carveOut: { address: 'Para 5.1 proviso', entityTypes: ['Upper Layer NBFCs'], kind: 'only', confirmed: false,
    line: 'Who it covers may be narrower: see para 5.1 proviso' } };
  vi.spyOn(adminApi, 'decideCarveOut').mockImplementation(async () => {
    item = { ...item, applicabilityFrom: 'carve_out',
      carveOut: { ...item.carveOut!, confirmed: true, line: 'Covers only Upper Layer NBFCs, as para 5.1 proviso says' } };
    return item;
  });
  open();
  expect(await screen.findByText(/Who it covers may be narrower: see para 5.1 proviso\. It names: Upper Layer NBFCs\./)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Confirm: it covers only Upper Layer NBFCs' }));
  await waitFor(() => expect(adminApi.decideCarveOut).toHaveBeenCalledWith('a', { decision: 'confirm' }));
  await waitFor(() => expect(screen.getByText('Covers only Upper Layer NBFCs, as para 5.1 proviso says. An editor confirmed it.')).toHaveFocus());
});

it('words an exclusion as one, so it never reads as "covers only"', async () => {
  item = { ...item, carveOut: { address: 'Para 5', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: false,
    line: 'Who it covers may be narrower: see para 5' } };
  const { unmount } = open();
  expect(await screen.findByText(/Who it covers may be narrower: see para 5\. It leaves out: Base Layer NBFCs\./)).toBeInTheDocument();
  expect(screen.getByRole('button', { name: "Confirm: it doesn't cover Base Layer NBFCs" })).toBeInTheDocument();
  expect(screen.queryByText(/covers only/i)).not.toBeInTheDocument();
  unmount();
  item = { ...item, applicabilityFrom: 'carve_out', carveOut: { ...item.carveOut!, confirmed: true, line: "Doesn't cover Base Layer NBFCs, as para 5 says" } };
  open();
  expect(await screen.findByText("Doesn't cover Base Layer NBFCs, as para 5 says. An editor confirmed it.")).toBeInTheDocument();
});

it('says a carve-out was set aside once the server stops sending it, and shows a 409 in the server\'s words', async () => {
  item = { ...item, carveOut: { address: 'Para 5', entityTypes: ['HFCs'], kind: 'excludes', confirmed: false, line: 'Who it covers may be narrower: see para 5' } };
  vi.spyOn(adminApi, 'decideCarveOut')
    .mockRejectedValueOnce(new ApiError(409, 'This carve-out is already set aside.'))
    .mockImplementationOnce(async () => { item = { ...item, carveOut: undefined }; return item; });
  open();
  fireEvent.change(await screen.findByLabelText(/Note \(needed if it doesn't narrow it\)/), { target: { value: 'It only explains.' } });
  fireEvent.click(screen.getByRole('button', { name: "It doesn't narrow it" }));
  expect(await screen.findByText('This carve-out is already set aside.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: "It doesn't narrow it" }));
  await waitFor(() => expect(screen.getByText('Set aside: who it covers stays as before. The note is kept in its history.')).toHaveFocus());
  expect(screen.queryByRole('button', { name: /^Confirm:/ })).not.toBeInTheDocument();
});

it('needs a note to set a carve-out aside, and says when the server can\'t save it', async () => {
  item = { ...item, carveOut: { address: 'Ch IV, 3', entityTypes: [], kind: 'only', confirmed: false, line: 'Who it covers may be narrower: see Ch IV, 3' } };
  vi.spyOn(adminApi, 'decideCarveOut').mockRejectedValue(new ApiError(404, 'Not found'));
  open();
  fireEvent.click(await screen.findByRole('button', { name: "It doesn't narrow it" }));
  const note = screen.getByLabelText(/Note \(needed if it doesn't narrow it\)/);
  expect(note).toHaveFocus();
  expect(adminApi.decideCarveOut).not.toHaveBeenCalled();
  fireEvent.change(note, { target: { value: 'It only explains.' } });
  fireEvent.click(screen.getByRole('button', { name: "It doesn't narrow it" }));
  await waitFor(() => expect(adminApi.decideCarveOut).toHaveBeenCalledWith('a', { decision: 'reject', note: 'It only explains.' }));
  expect(await screen.findByText("This server can't save carve-outs yet.")).toBeInTheDocument();
});

it('says a confirmed carve-out is in force', async () => {
  item = { ...item, applicabilityFrom: 'carve_out', carveOut: { address: 'Para 5.1 proviso', entityTypes: ['NBFC-UL'], kind: 'only', confirmed: true,
    line: 'Covers only NBFC-UL, as para 5.1 proviso says' } };
  open();
  expect(await screen.findByText('Covers only NBFC-UL, as para 5.1 proviso says. An editor confirmed it.')).toBeInTheDocument();
  expect(screen.getByText("Who it covers: narrowed by RBI's own text, confirmed by an editor")).toBeInTheDocument();
});

it('shows where a retired duty went, linked to its review, and the way to settle an unknown one', async () => {
  item = { ...item, retiredAt: '2026-06-01T00:00:00Z', successor: { kind: 'carried_into', code: 'FRM-021', title: 'Report frauds', documentCode: 'md-2' } };
  const { unmount } = open();
  const verdicts = await screen.findByRole('region', { name: 'Decide' });
  expect(within(verdicts).getByText(/^Carried into/)).toHaveTextContent('Carried into FRM-021 (Report frauds)');
  expect(within(verdicts).getByRole('link', { name: 'FRM-021' })).toHaveAttribute('href', '/admin/review?ob=FRM-021');
  expect(within(verdicts).queryByRole('button', { name: 'Take back' })).not.toBeInTheDocument();
  unmount();
  item = { ...item, successor: { kind: 'unknown' } };
  open();
  expect(await screen.findByText("Where it went isn't known yet")).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Settle where it went' })).toHaveAttribute('href', '/admin/successors');
});
