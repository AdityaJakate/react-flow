import { fireEvent, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { renderPage } from '../../test/render';
import { FollowButton } from './FollowButton';
import { FOLLOWING_KEY, FOLLOW_LIMIT } from './following';

afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it('follows and stops following, pressed state and live message included', () => {
  renderPage(<FollowButton kind="doc" value="md-1" label="KYC Directions, 2025" name="KYC Directions" />);
  const button = screen.getByRole('button', { name: 'Follow' });
  expect(button).toHaveAttribute('aria-pressed', 'false');
  fireEvent.click(button);
  expect(screen.getByRole('button', { name: 'Following' })).toHaveAttribute('aria-pressed', 'true');
  expect(screen.getByTestId('live-region')).toHaveTextContent('Following KYC Directions. New changes show on Overview.');
  expect(JSON.parse(localStorage.getItem(FOLLOWING_KEY)!)[0]).toMatchObject({ kind: 'doc', value: 'md-1', label: 'KYC Directions, 2025' });
  fireEvent.click(screen.getByRole('button', { name: 'Following' }));
  expect(screen.getByTestId('live-region')).toHaveTextContent('Stopped following KYC Directions.');
});

it('says the list is full instead of following', () => {
  localStorage.setItem(FOLLOWING_KEY, JSON.stringify(Array.from({ length: FOLLOW_LIMIT }, (_, i) => ({ kind: 'doc', value: `d${i}`, label: 'd', since: '2026-12-01T00:00:00Z' }))));
  renderPage(<FollowButton kind="term" value="gold" label={'"gold"'} look="text" />);
  fireEvent.click(screen.getByRole('button', { name: '"gold"' }));
  expect(screen.getByRole('alert')).toHaveTextContent('You can follow up to 50 things. Stop following one to add another.');
  expect(screen.getByRole('button', { name: '"gold"' })).toHaveAttribute('aria-pressed', 'false');
});

it('is hidden where the browser keeps no list', () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
  renderPage(<FollowButton kind="doc" value="md-1" label="KYC" />);
  expect(screen.queryByRole('button')).not.toBeInTheDocument();
});

it('says so when the browser refuses to save, though it let the site keep a list before', () => {
  renderPage(<FollowButton kind="doc" value="md-1" label="KYC" />);
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('quota'); });
  fireEvent.click(screen.getByRole('button', { name: 'Follow' }));
  expect(screen.getByRole('alert')).toHaveTextContent("Your browser isn't letting this site keep a list, so following doesn't work here.");
  expect(screen.getByRole('button', { name: 'Follow' })).toHaveAttribute('aria-pressed', 'false');
});
