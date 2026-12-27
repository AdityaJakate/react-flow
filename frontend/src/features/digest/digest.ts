import type { EntityType, Profile } from '../../api/types';
import { toOption } from '../../components/ui/CheckChips';

export const EMAIL_MAX = 320;
const EMAIL_SHAPE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export const isEmailShape = (s: string) => EMAIL_SHAPE.test(s.trim());

/** What is wrong with an address typed for the weekly email, or undefined when it looks right. */
export function emailError(email: string): string | undefined {
  const s = email.trim();
  if (s.length > EMAIL_MAX) return 'That address is too long.';
  if (!isEmailShape(s)) return 'Enter an email address, like name@example.com.';
  return undefined;
}

/** The saved answers in words, in the order the setup asks them: "NBFC, Middle Layer, Gold loans". */
export function answersText(profile: Profile, type?: Pick<EntityType, 'attributeSchema'>): string {
  const parts: string[] = profile.entityType ? [profile.entityType] : [];
  const fields = type?.attributeSchema.fields ?? Object.keys(profile).filter((k) => k !== 'entityType').map((key) => ({ key, options: undefined }));
  for (const f of fields) {
    const answer = profile[f.key];
    const values = Array.isArray(answer) ? answer : answer ? [answer] : [];
    const labelOf = (v: string) => f.options?.map(toOption).find((o) => o.value === v)?.label ?? v;
    parts.push(...values.map(labelOf));
  }
  return parts.join(', ');
}

export const privacyNote = (answers: string) =>
  `We'll send a link to confirm. We keep only your email address and your answers (${answers}). One click in any email stops them.`;

export type DigestOutcome = 'confirmed' | 'confirmInvalid' | 'stopped' | 'stopInvalid';

export const DIGEST_OUTCOMES: Record<DigestOutcome, { title: string; body: string }> = {
  confirmed: { title: 'Weekly email is on',
    body: 'The first one comes on the next Monday with something new for your answers. Every email has a one-click stop link.' },
  confirmInvalid: { title: "This link doesn't work", body: 'It may have expired (links last 7 days) or been used. Sign up again on Overview.' },
  stopped: { title: 'Weekly emails stopped', body: "You won't get any more. You can sign up again on Overview any time." },
  stopInvalid: { title: "This stop link isn't valid", body: 'If emails still arrive, use the stop link in the newest one.' },
};

/** The landing page's outcome from its address: `?status=invalid` means the link didn't work. */
export function outcomeOf(page: 'confirmed' | 'stopped', status: string | null): DigestOutcome {
  const invalid = status === 'invalid';
  if (page === 'confirmed') return invalid ? 'confirmInvalid' : 'confirmed';
  return invalid ? 'stopInvalid' : 'stopped';
}
