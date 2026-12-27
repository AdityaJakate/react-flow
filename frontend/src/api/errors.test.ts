import { expect, it } from 'vitest';
import { ApiError } from './client';
import { failureText, isSignedOut } from './errors';

const copy = { tooMany: 'Slow down.', failed: 'It failed.' };

it('says to slow down on 429, gives the server its words on 400, and the general line otherwise', () => {
  expect(failureText(new ApiError(429, 'x'), copy)).toBe('Slow down.');
  expect(failureText(new ApiError(400, 'Choose your entity type first.'), copy)).toBe('Choose your entity type first.');
  expect(failureText(new ApiError(503, 'Weekly email is not set up on this site.'), copy)).toBe('It failed.');
  expect(failureText(new Error('boom'), copy)).toBe('It failed.');
});

it('knows a 401 means the editor was signed out', () => {
  expect(isSignedOut(new ApiError(401, ''))).toBe(true);
  expect(isSignedOut(new ApiError(403, ''))).toBe(false);
});
