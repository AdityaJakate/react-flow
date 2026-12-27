import type { MouseEvent } from 'react';
import type { Chapter } from '../../api/types';
import { chapterHeadingId, hasNotices } from './reader';

/** The list of chapters, with a dot where a paragraph has a change notice. Choosing one opens it and moves there. */
export function ChapterContents({ chapters, active, onChoose }:
  { chapters: Chapter[]; active?: string; onChoose: (code: string) => void }) {
  const anyNotices = chapters.some(hasNotices);
  const choose = (e: MouseEvent, code: string) => { e.preventDefault(); onChoose(code); };
  return (
    <>
      <ol className="contents-list">
        {chapters.map((c) => {
          const changed = hasNotices(c);
          return (
            <li key={c.code}>
              <a href={`#${chapterHeadingId(c.code)}`} onClick={(e) => choose(e, c.code)}
                 className={c.code === active ? 'is-current' : undefined} aria-current={c.code === active ? 'location' : undefined}>
                <span>{c.name}</span>
                {changed && <><span className="change-dot" aria-hidden /><span className="sr-only"> (has changes)</span></>}
              </a>
            </li>
          );
        })}
      </ol>
      {anyNotices && <p className="small muted contents-key"><span className="change-dot" aria-hidden /> Has a change notice</p>}
    </>
  );
}
