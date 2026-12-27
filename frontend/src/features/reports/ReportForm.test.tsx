import { fireEvent, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../../api/client';
import { renderPage } from '../../test/render';
import { ReportErrorToggle } from './ReportError';

afterEach(() => vi.restoreAllMocks());

const duty = { code: 'o1', title: 'Keep records' };
const openForm = () => {
  renderPage(<ReportErrorToggle obligation={duty} />);
  fireEvent.click(screen.getByRole('button', { name: /Report an error/ }));
};

it('opens beneath its button with the keyboard in the text box', () => {
  openForm();
  expect(screen.getByRole('button', { name: /Report an error/ })).toHaveAttribute('aria-expanded', 'true');
  expect(screen.getByText("Tell us what's wrong. An editor reads every report.")).toBeInTheDocument();
  expect(screen.getByText('About: Keep records')).toBeInTheDocument();
  expect(screen.getByLabelText("What's wrong")).toHaveFocus();
  expect(screen.getByLabelText("What's wrong")).toHaveAccessibleDescription(/^Say which words, date or paragraph look wrong\. 10 to 2,000 characters\.\s*$/);
});

it('ties each error to its field and focuses the first', () => {
  openForm();
  fireEvent.change(screen.getByLabelText('Your email (optional)'), { target: { value: 'call me' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send report' }));
  const message = screen.getByLabelText("What's wrong");
  expect(message).toHaveAttribute('aria-invalid', 'true');
  expect(message).toHaveAccessibleDescription(/Write at least 10 characters\./);
  expect(message).toHaveFocus();
  fireEvent.change(message, { target: { value: 'The date in para 4 is wrong.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send report' }));
  expect(screen.getByLabelText('Your email (optional)')).toHaveFocus();
  expect(screen.getByLabelText('Your email (optional)')).toHaveAccessibleDescription(/Enter an email address, or leave this empty\./);
});

it('sends the report and thanks the reader', async () => {
  const report = vi.spyOn(api, 'report').mockResolvedValue(undefined);
  openForm();
  fireEvent.change(screen.getByLabelText("What's wrong"), { target: { value: '  The date in para 4 is wrong.  ' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send report' }));
  const thanks = await screen.findByText('Thanks. An editor will read it.');
  expect(thanks).toHaveAttribute('role', 'status');
  expect(thanks).toHaveFocus();
  expect(report).toHaveBeenCalledWith({ obligationCode: 'o1', message: 'The date in para 4 is wrong.', contact: undefined });
});

it('keeps the words after a failure and says to wait after too many', async () => {
  vi.spyOn(api, 'report').mockRejectedValueOnce(new ApiError(500, '')).mockRejectedValueOnce(new ApiError(429, ''));
  openForm();
  fireEvent.change(screen.getByLabelText("What's wrong"), { target: { value: 'The date in para 4 is wrong.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send report' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't send. Your words are still here. Try again.");
  expect(screen.getByLabelText("What's wrong")).toHaveValue('The date in para 4 is wrong.');
  fireEvent.click(screen.getByRole('button', { name: 'Send report' }));
  expect(await screen.findByText('Too many reports from here. Try again in a few minutes.')).toBeInTheDocument();
});

it('closes on Cancel, back on its button', () => {
  openForm();
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByLabelText("What's wrong")).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Report an error/ })).toHaveFocus();
});

it('reads the count aloud only near the limit', () => {
  openForm();
  const box = screen.getByLabelText("What's wrong");
  fireEvent.change(box, { target: { value: 'x'.repeat(120) } });
  const live = document.querySelector('.report-form [aria-live="polite"]')!;
  expect(live).toBeEmptyDOMElement();
  fireEvent.change(box, { target: { value: 'x'.repeat(1950) } });
  expect(live).toHaveTextContent('1,950 of 2,000');
});
