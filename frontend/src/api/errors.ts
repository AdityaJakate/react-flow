import { ApiError } from './client';

/** What to say when a request fails: the copy for too many tries, the server's own words for a bad request, else `failed`. */
export function failureText(error: unknown, copy: { tooMany: string; failed: string }): string {
  if (error instanceof ApiError) {
    if (error.status === 429) return copy.tooMany;
    if (error.status === 400 && error.message) return error.message;
  }
  return copy.failed;
}

/** A request the server refused because the editor is no longer signed in. */
export const isSignedOut = (error: unknown) => error instanceof ApiError && error.status === 401;
