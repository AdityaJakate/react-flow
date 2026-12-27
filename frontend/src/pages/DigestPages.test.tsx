import { fireEvent, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { renderPage } from '../test/render';
import { DigestActionPage, DigestResultPage } from './DigestPages';

afterEach(() => vi.restoreAllMocks());

it('changes nothing until Confirm is pressed, then posts the token', async () => {
  const confirm = vi.spyOn(api, 'confirmDigest').mockResolvedValue({ status: 'confirmed' });
  renderPage(<DigestActionPage action="confirm" />, { path: '/digest/confirm?token=abc' });
  expect(screen.getByRole('heading', { name: 'Confirm your weekly email' })).toBeInTheDocument();
  expect(confirm).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }));
  expect(await screen.findByRole('heading', { name: 'Weekly email is on' })).toHaveFocus();
  expect(confirm).toHaveBeenCalledWith('abc');
  expect(screen.getByRole('link', { name: 'Go to Overview' })).toHaveAttribute('href', '/overview');
});

it('says when a confirm link is no good', async () => {
  vi.spyOn(api, 'confirmDigest').mockResolvedValue({ status: 'invalid' });
  renderPage(<DigestActionPage action="confirm" />, { path: '/digest/confirm?token=old' });
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }));
  expect(await screen.findByRole('heading', { name: "This link doesn't work" })).toBeInTheDocument();
});

it('stops the email only on Stop, and shows an error it can retry', async () => {
  const stop = vi.spyOn(api, 'stopDigest').mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({});
  renderPage(<DigestActionPage action="stop" />, { path: '/digest/stop?token=t1' });
  expect(stop).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Stop' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't reach the server");
  fireEvent.click(screen.getByRole('button', { name: 'Stop' }));
  expect(await screen.findByRole('heading', { name: 'Weekly emails stopped' })).toBeInTheDocument();
  expect(stop).toHaveBeenCalledWith('t1');
});

it('treats a link without a token as not valid', () => {
  renderPage(<DigestActionPage action="stop" />, { path: '/digest/stop' });
  expect(screen.getByRole('heading', { name: "This stop link isn't valid" })).toBeInTheDocument();
});

it('keeps the landing pages the API redirects to', () => {
  const { unmount } = renderPage(<DigestResultPage page="confirmed" />, { path: '/digest/confirmed' });
  expect(screen.getByRole('heading', { name: 'Weekly email is on' })).toBeInTheDocument();
  unmount();
  renderPage(<DigestResultPage page="stopped" />, { path: '/digest/stopped?status=invalid' });
  expect(screen.getByRole('heading', { name: "This stop link isn't valid" })).toBeInTheDocument();
  expect(document.title).toMatch(/^Weekly email/);
});
