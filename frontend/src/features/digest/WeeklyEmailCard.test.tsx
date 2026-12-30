import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../../api/client';
import { renderPage } from '../../test/render';
import { TERMS_VERSION } from '../terms/terms';
import { WeeklyEmailCard } from './WeeklyEmailCard';

const profile = { entityType: 'NBFC', layer: 'Middle Layer' };

beforeEach(() => {
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [
    { code: 'NBFC', name: 'NBFC', regulator: 'RBI', loaded: true, attributeSchema: { fields: [{ key: 'layer', label: 'Layer', type: 'select', options: ['Middle Layer'] }] } },
  ] });
});
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

const show = (available = true, gate?: { met: boolean; reasons: string[]; line: string }) => {
  vi.spyOn(api, 'digest').mockResolvedValue({ available, gate });
  return renderPage(<WeeklyEmailCard profile={profile} />);
};

it('hides itself where mail is not set up, or without answers', async () => {
  const { container } = show(false);
  await waitFor(() => expect(api.digest).toHaveBeenCalled());
  expect(container.querySelector('#weekly-email')).toBeNull();
});

it('says what it sends and exactly what is kept', async () => {
  show(true, { met: false, reasons: [], line: 'This register is still being checked: 55.7% of duties have no due date yet.' });
  expect(await screen.findByRole('region', { name: 'Weekly email' })).toBeInTheDocument();
  expect(screen.getByText(/On Mondays: new and changed documents/)).toBeInTheDocument();
  expect(await screen.findByText(/We keep only your email address and your answers \(NBFC, Middle Layer\)/)).toBeInTheDocument();
  expect(screen.getByText('This register is still being checked: 55.7% of duties have no due date yet. Emails start once this register has finished its checks. You can sign up now.')).toBeInTheDocument();
  expect(screen.getByLabelText('Email address')).toHaveAttribute('autocomplete', 'email');
});

it('says nothing about the checks once they are met, or when the server does not say', async () => {
  show(true, { met: true, reasons: [], line: 'Every check on this register is met.' });
  await screen.findByRole('region', { name: 'Weekly email' });
  expect(screen.queryByText(/Emails start once/)).not.toBeInTheDocument();
});

it('ties a bad address to the field and keeps the keyboard there', async () => {
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Send me a confirm link' }));
  const field = screen.getByLabelText('Email address');
  expect(field).toHaveAttribute('aria-invalid', 'true');
  expect(field).toHaveAccessibleDescription('Enter an email address, like name@example.com.');
  expect(field).toHaveFocus();
});

it('sends the address with the answers, then says to check the inbox', async () => {
  const subscribe = vi.spyOn(api, 'subscribe').mockResolvedValue(undefined);
  show();
  fireEvent.change(await screen.findByLabelText('Email address'), { target: { value: ' me@example.com ' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send me a confirm link' }));
  const status = await screen.findByText(/^Check your inbox\. If me@example\.com is right, a confirm link is on its way\./);
  expect(status).toHaveAttribute('role', 'status');
  expect(status).toHaveFocus();
  expect(subscribe).toHaveBeenCalledWith('me@example.com', profile, TERMS_VERSION);
  // The address goes to the server only.
  const stored = Object.keys(localStorage).map((k) => localStorage.getItem(k)).join(' ') + document.cookie;
  expect(stored).not.toContain('me@example.com');
  fireEvent.click(screen.getByRole('button', { name: 'Use a different address' }));
  expect(screen.getByLabelText('Email address')).toHaveValue('');
});

it('says to wait after too many tries, and keeps the address', async () => {
  vi.spyOn(api, 'subscribe').mockRejectedValue(new ApiError(429, ''));
  show();
  fireEvent.change(await screen.findByLabelText('Email address'), { target: { value: 'me@example.com' } });
  fireEvent.click(screen.getByRole('button', { name: 'Send me a confirm link' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Too many tries from here. Wait a minute and try again.');
  expect(screen.getByLabelText('Email address')).toHaveValue('me@example.com');
});

it('shows the short terms at sign-up until they have been seen', async () => {
  vi.spyOn(api, 'subscribe').mockResolvedValue(undefined);
  show();
  fireEvent.change(await screen.findByLabelText('Email address'), { target: { value: 'me@example.com' } });
  expect(screen.getByText(/you decide what applies to you\. Lines are labelled by how far they were checked/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Read the full terms of use' })).toHaveAttribute('href', '/terms');
  fireEvent.click(screen.getByRole('button', { name: 'Send me a confirm link' }));
  await screen.findByText(/^Check your inbox/);
  expect(localStorage.getItem('rbi.termsSeen')).toBe(TERMS_VERSION);
});
