import { fireEvent, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../../api/client';
import { renderPage } from '../../test/render';
import { ReportErrorToggle } from './ReportError';

afterEach(() => vi.restoreAllMocks());

const duty = { code: 'o1', title: 'Keep records' };
const openForm = () => {
  renderPage(<ReportErrorToggle obligation={duty} />);
  fireEvent.click(screen.getByRole('button', { name: 'Looks wrong' }));
};
const send = () => fireEvent.click(screen.getByRole('button', { name: 'Send report' }));

it('opens with one tap beneath its button, with the keyboard on the first choice', () => {
  openForm();
  expect(screen.getByRole('button', { name: 'Looks wrong' })).toHaveAttribute('aria-expanded', 'true');
  expect(screen.getByRole('heading', { name: 'What looks wrong?' })).toBeInTheDocument();
  expect(screen.getByText('About: Keep records')).toBeInTheDocument();
  const group = screen.getByRole('group', { name: 'Pick one' });
  expect(group).toBeInTheDocument();
  expect(screen.getByRole('radio', { name: 'The date or deadline' })).toHaveFocus();
  for (const name of ['Who it covers', "The meaning changed from RBI's words", 'A duty is missing', 'Something else']) {
    expect(screen.getByRole('radio', { name })).toBeInTheDocument();
  }
});

it('warns about confidential information and gives the DPDP notice with the email box', () => {
  openForm();
  expect(screen.getByText("Please don't paste confidential information about your entity or customers.")).toBeInTheDocument();
  expect(screen.getByLabelText("Email, if you'd like a reply (optional)"))
    .toHaveAccessibleDescription('We use your email only to reply about this report, and delete it 90 days after the report is closed.');
  expect(screen.getByText(/After sending you get a link to follow it/)).toBeInTheDocument();
});

it('needs a choice, then a valid address if one is given, focusing what is wrong', () => {
  openForm();
  fireEvent.change(screen.getByLabelText("Email, if you'd like a reply (optional)"), { target: { value: 'call me' } });
  send();
  expect(screen.getByText('Pick what looks wrong.')).toBeInTheDocument();
  expect(screen.getByRole('group', { name: 'Pick one' })).toHaveAccessibleDescription('Pick what looks wrong.');
  expect(screen.getByRole('radio', { name: 'The date or deadline' })).toHaveFocus();
  fireEvent.click(screen.getByRole('radio', { name: 'Who it covers' }));
  expect(screen.queryByText('Pick what looks wrong.')).not.toBeInTheDocument();
  send();
  const email = screen.getByLabelText("Email, if you'd like a reply (optional)");
  expect(email).toHaveFocus();
  expect(email).toHaveAccessibleDescription(/Enter an email address, or leave this empty\./);
});

it('sends the kind and gives the tracking link', async () => {
  const report = vi.spyOn(api, 'report').mockResolvedValue({ token: 'tok-1' });
  openForm();
  fireEvent.click(screen.getByRole('radio', { name: 'The date or deadline' }));
  fireEvent.change(screen.getByLabelText('Tell us more (optional)'), { target: { value: '  Para 4 says 21 days, not 14.  ' } });
  fireEvent.change(screen.getByLabelText("Email, if you'd like a reply (optional)"), { target: { value: 'me@example.com' } });
  send();
  const thanks = (await screen.findByText('Thanks. An editor will read it.')).closest('[role="status"]')!;
  expect(thanks).toHaveFocus();
  expect(screen.getByRole('link', { name: "your report's status" })).toHaveAttribute('href', '/reports/tok-1');
  expect(report).toHaveBeenCalledWith({ obligationCode: 'o1', type: 'date_or_deadline', message: 'Para 4 says 21 days, not 14.', contact: 'me@example.com' });
});

it('works with an older server that sends no token, sending a sentence when no words were typed', async () => {
  const report = vi.spyOn(api, 'report').mockResolvedValue(undefined);
  openForm();
  fireEvent.click(screen.getByRole('radio', { name: 'A duty is missing' }));
  send();
  expect(await screen.findByText('Thanks. An editor will read it.')).toBeInTheDocument();
  expect(screen.queryByRole('link')).not.toBeInTheDocument();
  expect(report).toHaveBeenCalledWith({ obligationCode: 'o1', type: 'missing_duty', message: 'A duty is missing.', contact: undefined });
});

it('keeps the words after a failure and says to wait after too many', async () => {
  vi.spyOn(api, 'report').mockRejectedValueOnce(new ApiError(500, '')).mockRejectedValueOnce(new ApiError(429, ''));
  openForm();
  fireEvent.click(screen.getByRole('radio', { name: 'Something else' }));
  fireEvent.change(screen.getByLabelText('Tell us more (optional)'), { target: { value: 'The date in para 4 is wrong.' } });
  send();
  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't send. Your words are still here. Try again.");
  expect(screen.getByLabelText('Tell us more (optional)')).toHaveValue('The date in para 4 is wrong.');
  send();
  expect(await screen.findByText('Too many reports from here. Try again in a few minutes.')).toBeInTheDocument();
});

it('closes on Cancel, back on its button', () => {
  openForm();
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByRole('group', { name: 'Pick one' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Looks wrong' })).toHaveFocus();
});

it('reads the count aloud only near the limit', () => {
  openForm();
  const box = screen.getByLabelText('Tell us more (optional)');
  fireEvent.change(box, { target: { value: 'x'.repeat(120) } });
  const live = document.querySelector('.report-form [aria-live="polite"]')!;
  expect(live).toBeEmptyDOMElement();
  fireEvent.change(box, { target: { value: 'x'.repeat(1950) } });
  expect(live).toHaveTextContent('1,950 of 2,000');
});
