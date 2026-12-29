import { useCallback, useEffect, useMemo, useRef, useState, type FocusEvent } from 'react';
import { flushSync } from 'react-dom';
import { Link, useLocation } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { DefinedTermRef, DocumentDetail, LinkedFaq, Paragraph } from '../../api/types';
import { RbiButton } from '../../components/DocBits';
import { Badge, Button, Card, Collapse, EmptyState, Icon, SidePanel, TextButton } from '../../components/ui';
import { useCopyLink } from '../../hooks/useCopyLink';
import { TermPieces } from '../definitions/DefinedTerm';
import { paragraphTermPieces, termsOf } from '../definitions/definitions';
import { DocumentFaqs, FaqList } from '../faqs/FaqList';
import { notYetLine } from './asOn';
import { ChapterContents } from './ChapterContents';
import { ParagraphNotices } from './ParagraphNotices';
import { ParagraphVersionLine, isDeletedLater } from './ParagraphVersionLine';
import { ParagraphVersions } from './ParagraphVersions';
import { chapterHeadingId, findParagraph, initialOpenChapters, paraFromHash, paraId, paraUrl } from './reader';

/** The chapter whose heading is nearest the top of the screen, for the contents list. */
function useChapterInView(codes: string[]) {
  const [active, setActive] = useState<string | undefined>(codes[0]);
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined' || codes.length === 0) return;
    const seen = new Map<string, boolean>();
    const io = new IntersectionObserver((entries) => {
      for (const e of entries) seen.set((e.target as HTMLElement).dataset.chapter!, e.isIntersecting);
      const first = codes.find((c) => seen.get(c));
      if (first) setActive(first);
    }, { rootMargin: '0px 0px -60% 0px' });
    document.querySelectorAll<HTMLElement>('[data-chapter]').forEach((el) => io.observe(el));
    return () => io.disconnect();
  }, [codes]);
  return active;
}

/** Opens every chapter while the page prints, since a closed chapter's text isn't on the page. */
function useOpenAllForPrint(openAll: () => void) {
  useEffect(() => {
    const before = () => flushSync(openAll);
    window.addEventListener('beforeprint', before);
    return () => window.removeEventListener('beforeprint', before);
  }, [openAll]);
}

type ParagraphProps = {
  /** The document's code, for the paragraph's versions. */
  code: string;
  p: Paragraph; target: boolean; onLeave: () => void; copied: boolean; onCopy: (no: string) => void;
  /** The date a dated reader shows: paragraphs not yet in force on it are dimmed and say so. */
  onDate?: string;
  faqs?: LinkedFaq[];
  /** The document's defined terms (phase 3): each is a button with its definition, once per paragraph. */
  terms?: DefinedTermRef[];
};

function ParagraphView({ code, p, target, onLeave, copied, onCopy, onDate, faqs, terms }: ParagraphProps) {
  const { search } = useLocation();
  const notYet = !!onDate && p.inForceOnDate === false;
  const deleted = isDeletedLater(p, onDate);
  // Each term is a button once per paragraph, across its parts.
  const parts = p.text ? paragraphTermPieces(p.text.split('\n\n'), terms) : [];
  // The highlight stays until the keyboard leaves the paragraph.
  const blur = (e: FocusEvent<HTMLElement>) => { if (!e.currentTarget.contains(e.relatedTarget as Node | null)) onLeave(); };
  return (
    <article className={['para', target && 'is-target', notYet && 'is-not-yet', deleted && 'is-deleted'].filter(Boolean).join(' ')} id={p.no ? paraId(p.no) : undefined} tabIndex={p.no ? -1 : undefined}
             onBlur={target ? blur : undefined} aria-label={p.no ? `Paragraph ${p.no}` : undefined}>
      <header>
        {p.no && <Link className="para-no" to={{ search, hash: `#${paraId(encodeURIComponent(p.no))}` }}>{p.no}</Link>}
        <h3>{p.heading}</h3>
        {p.changeLabel && <Badge tone="purple">{p.changeLabel}</Badge>}
        {p.no && (
          <Button variant="ghost" size="sm" icon="link" className="copy-link" aria-label={`${copied ? 'Link copied' : 'Copy link'} to paragraph ${p.no}`}
                  onClick={() => onCopy(p.no)}>{copied ? 'Link copied' : 'Copy link'}</Button>
        )}
      </header>
      {notYet && <p className="small not-yet-line">{notYetLine(onDate!, p.inForceFrom)}</p>}
      <ParagraphNotices notices={p.notices} onDate={onDate} />
      <ParagraphVersionLine p={p} onDate={onDate} />
      {parts.map((pieces, j) => <p key={j} className="para-text"><TermPieces pieces={pieces} /></p>)}
      {p.address && (p.version?.versions ?? 1) > 1 && <ParagraphVersions code={code} address={p.address} count={p.version!.versions!} />}
      {p.plain && <p><strong>In plain words: </strong>{p.plain}</p>}
      {p.note && <p className="para-note"><Icon name="sparkle" size={14} /> {p.note}</p>}
      {(p.history?.length ?? 0) > 0 && (
        <ul className="history">{p.history!.map((h, i) => <li key={i}><span>{h.when}</span>{h.what}</li>)}</ul>
      )}
      <FaqList faqs={faqs} />
    </article>
  );
}

/**
 * The document's text in chapters. The first chapter and those with changes start open; a link to a paragraph
 * (#para-11A, from search or another page) opens its chapter, scrolls to it and moves the keyboard there.
 */
export function FullText({ d }: { d: DocumentDetail }) {
  const { hash, key } = useLocation();
  const chapters = d.chapters;
  const asked = paraFromHash(hash);
  const found = useMemo(() => (asked ? findParagraph(chapters, asked) : undefined), [chapters, asked]);
  const [open, setOpen] = useState(() => initialOpenChapters(chapters, found?.chapter));
  const [target, setTarget] = useState<string>();
  const [focusChapter, setFocusChapter] = useState<string>();
  const [contentsOpen, setContentsOpen] = useState(false);
  const codes = useMemo(() => chapters.map((c) => c.code), [chapters]);
  const active = useChapterInView(codes);
  const { copied, message, copy } = useCopyLink();
  const onDate = d.asOn && !d.asOn.isToday ? d.asOn.date : undefined;
  const faqs = d.faqs;
  const termsQ = useQuery({ queryKey: ['doc-terms', d.document.code], queryFn: () => api.terms(d.document.code), staleTime: 3600_000, retry: false });
  const terms = useMemo(() => termsOf(termsQ.data), [termsQ.data]);

  const setChapter = (code: string, on: boolean) => setOpen((s) => {
    if (s.has(code) === on) return s;
    const next = new Set(s);
    if (on) next.add(code); else next.delete(code);
    return next;
  });
  const openAll = useCallback(() => setOpen(new Set(codes)), [codes]);
  useOpenAllForPrint(openAll);

  // A new link to a paragraph: open its chapter first; the next effect runs once it is on the page.
  useEffect(() => { if (found) setChapter(found.chapter, true); }, [found, key]);
  const targetOpen = !!found && open.has(found.chapter);
  // Lands once per link followed, not again each time its chapter is closed and opened.
  const landed = useRef<string>();
  useEffect(() => {
    if (!found || !targetOpen || landed.current === key) return;
    const el = document.getElementById(paraId(found.no));
    if (!el) return;
    landed.current = key;
    setTarget(found.no);
    el.scrollIntoView?.({ block: 'start' });
    el.focus({ preventScroll: true });
  }, [found, targetOpen, key]);

  useEffect(() => {
    if (!focusChapter || !open.has(focusChapter)) return;
    const el = document.getElementById(chapterHeadingId(focusChapter));
    el?.scrollIntoView?.({ block: 'start' });
    el?.focus({ preventScroll: true });
    setFocusChapter(undefined);
  }, [focusChapter, open]);
  const goToChapter = (code: string) => { setContentsOpen(false); setChapter(code, true); setFocusChapter(code); };

  if (chapters.length === 0) return (
    <Card>
      {d.preamble && <p>{d.preamble}</p>}
      <DocumentFaqs faqs={faqs?.document} />
      <EmptyState title="Paragraphs aren't loaded for this document" action={<RbiButton url={d.document.sourceUrl} code={d.document.code} label="Read it on RBI's website" />}>
        The summary and links are here; the full text is on RBI's page.
      </EmptyState>
    </Card>
  );

  const contents = <ChapterContents chapters={chapters} active={active} onChoose={goToChapter} />;
  return (
    <div className="reader-full">
      <aside className="contents-aside">
        <nav aria-label="Contents"><h2 className="sub">Contents</h2>{contents}</nav>
      </aside>
      <div className="chapters">
        <div className="list-bar reader-tools">
          <div className="reader-tools-left">
            <TextButton onClick={openAll}>Open all</TextButton>
            <TextButton onClick={() => setOpen(new Set())}>Close all</TextButton>
          </div>
          <Button size="sm" icon="list" className="contents-button" onClick={() => setContentsOpen(true)}>Contents</Button>
        </div>
        {asked && !found && (
          <div className="banner">
            Paragraph {asked} isn't in the stored text. {d.document.sourceUrl
              ? <a href={d.document.sourceUrl} target="_blank" rel="noopener noreferrer">Read it on RBI's website.</a>
              : "Read it on RBI's website."}
          </div>
        )}
        {d.preamble && <p className="muted">{d.preamble}</p>}
        <DocumentFaqs faqs={faqs?.document} />
        {chapters.map((c) => (
          <div key={c.code} data-chapter={c.code}>
            <Collapse title={c.name} count={c.paragraphs.length} actions={c.ruleLabel && <Badge>{c.ruleLabel}</Badge>}
                      open={open.has(c.code)} onOpenChange={(on) => setChapter(c.code, on)} headingId={chapterHeadingId(c.code)}>
              <div>
                {c.paragraphs.map((p, i) => (
                  <ParagraphView key={`${p.no}-${i}`} code={d.document.code} p={p} target={!!p.no && p.no === target}
                                 onLeave={() => setTarget(undefined)} copied={copied === p.no}
                                 onCopy={(no) => copy(no, paraUrl(window.location.origin, d.document.code, no), `paragraph ${no}`)}
                                 onDate={onDate} faqs={p.no ? faqs?.byParagraph[p.no] : undefined} terms={terms} />
                ))}
              </div>
            </Collapse>
          </div>
        ))}
        <p className="sr-only" aria-live="polite">{message}</p>
      </div>
      <SidePanel open={contentsOpen} title="Contents" onClose={() => setContentsOpen(false)}>
        <nav aria-label="Contents">{contents}</nav>
      </SidePanel>
    </div>
  );
}
