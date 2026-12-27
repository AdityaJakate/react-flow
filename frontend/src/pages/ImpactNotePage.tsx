import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import { fmtDate } from '../api/format';
import type { ImpactNote } from '../api/types';
import { IndependenceLine } from '../components/IndependenceLine';
import { Badge, Button, ErrorState, LinkButton, Loading, PageHeader } from '../components/ui';
import { DRAFT_LABEL, isNoteType } from '../features/impact/impact';
import { AppliesSection, InstrumentSection, ObligationsSection, SignalsSection, SummarySection, TextChangesSection } from '../features/impact/ImpactSections';
import { useProfile } from '../features/profile/profile';
import { shortenTitle, usePageTitle } from '../hooks/usePageTitle';

const DraftLabel = () => <Badge tone="amber" className="draft-label">{DRAFT_LABEL}</Badge>;

/** A one-page, printable draft of what a notification changes and whether it applies to you. */
export function ImpactNotePage() {
  const { code = '' } = useParams();
  const { profile } = useProfile();
  const q = useQuery({ queryKey: ['impact', code, profile], queryFn: () => api.impact(code, profile) });
  const doc = q.data?.document;
  usePageTitle(doc ? `Impact note: ${shortenTitle(doc.shortTitle ?? doc.title)}`
    : q.error instanceof ApiError && q.error.status === 404 ? 'Not found' : undefined);

  if (q.isLoading) return <Loading />;
  if (q.error) return <ErrorState error={q.error} />;
  return <ImpactNoteView note={q.data!} />;
}

export function ImpactNoteView({ note }: { note: ImpactNote }) {
  const doc = note.document;
  return (
    <article className="impact-note" aria-labelledby="impact-title">
      <p className="print-only print-head">Impact note · {doc.shortTitle ?? doc.title} · {DRAFT_LABEL}</p>
      <PageHeader title={<span id="impact-title">Impact note</span>}
                  subtitle="A one-page draft for this notification. Print it or save it as PDF."
                  actions={<>
                    <LinkButton to={`/documents/${encodeURIComponent(doc.code)}`} size="sm" variant="ghost" icon="chevronLeft">Back to the document</LinkButton>
                    <Button variant="primary" icon="docs" onClick={() => window.print()}>Print or save as PDF</Button>
                  </>} />
      <DraftLabel />
      {!isNoteType(doc.type) && (
        <p className="note">Impact notes are made for notifications and amendments. This is a {doc.type.toLowerCase()}, so some parts may be empty.</p>
      )}
      <div className="stack impact-sections">
        <InstrumentSection note={note} />
        <SummarySection note={note} />
        <AppliesSection note={note} />
        <TextChangesSection note={note} />
        <ObligationsSection note={note} />
        <SignalsSection note={note} />
      </div>
      <footer className="impact-foot">
        <DraftLabel />
        <IndependenceLine readOn={note.textReadOn} />
        <p className="small muted">{note.aiParts ? 'AI parts are marked. ' : ''}Made on {fmtDate(note.generatedOn)}.</p>
      </footer>
    </article>
  );
}
