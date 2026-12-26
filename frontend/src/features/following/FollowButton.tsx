import { useState } from 'react';
import { Button, TextButton, useAnnounce } from '../../components/ui';
import { useWatchlist, type FollowInput } from '../../hooks/useWatchlist';
import { LIMIT_TEXT } from './following';

type Props = FollowInput & {
  /** The name the messages use, such as the document's short title. Defaults to the label. */
  name?: string;
  /** 'button' in a header; 'text' among filters, showing the label. */
  look?: 'button' | 'text';
};

/**
 * Follows or stops following a document or a theme in this browser. Hidden where the browser won't keep a list.
 * Says what happened in the live region; a full list is an error beside the button.
 */
export function FollowButton({ kind, value, label, name = label, look = 'button' }: Props) {
  const list = useWatchlist();
  const announce = useAnnounce();
  const [full, setFull] = useState(false);
  if (!list.available) return null;
  const on = list.isFollowing({ kind, value });
  const press = () => {
    if (on) {
      list.unfollow({ kind, value });
      setFull(false);
      announce(`Stopped following ${name}.`);
      return;
    }
    const outcome = list.follow({ kind, value, label });
    setFull(outcome === 'full');
    if (outcome === 'added') announce(`Following ${name}. New changes show on Overview.`);
  };
  const error = full && <span className="field-error follow-error" role="alert">{LIMIT_TEXT}</span>;
  if (look === 'text') {
    return <>
      <TextButton aria-pressed={on} className={`follow-text ${on ? 'is-on' : ''}`} onClick={press}>{label}</TextButton>
      {error}
    </>;
  }
  return <>
    <Button size="sm" icon={on ? 'check' : 'bookmark'} aria-pressed={on} onClick={press}>{on ? 'Following' : 'Follow'}</Button>
    {error}
  </>;
}
