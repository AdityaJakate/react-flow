import { useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type ReviewItem } from '../../api/admin';
import { Button, ErrorState, Loading } from '../../components/ui';
import { reviewedSentence } from './review';
import { ClassificationSection, CoversSection, ReportsSection, TextBeside } from './ReviewSections';
import { reviewKeys } from './useReviewMutation';

type Props = {
  code: string;
  onBack: () => void;
  /** Mark reviewed (true), or take the review back (false). */
  onSetReviewed: (item: ReviewItem, reviewed: boolean) => void;
  saving: boolean;
  saveError?: string;
};

/** One duty to check: RBI's text beside the AI's, the fixes an editor can make, the reports, and Mark reviewed or Take review back. */
export function ReviewDetail({ code, onBack, ...footer }: Props) {
  const q = useQuery({ queryKey: reviewKeys.item(code), queryFn: () => adminApi.reviewItem(code) });
  return (
    <div className="review-detail">
      <Button size="sm" variant="ghost" icon="chevronLeft" className="review-back" onClick={onBack}>Back to the queue</Button>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} />
        : <DetailBody key={code} item={q.data!} {...footer} />}
    </div>
  );
}

type FooterProps = Omit<Props, 'code' | 'onBack'> & { item: ReviewItem };

function DetailBody({ item, ...footer }: FooterProps) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => heading.current?.focus(), []);
  return (
    <>
      <header className="review-head">
        <h2 ref={heading} tabIndex={-1}>{item.title} <span className="mono muted">{item.code}</span></h2>
        <p className="small muted">
          <Link to={`/documents/${encodeURIComponent(item.documentCode)}?tab=obligations#ob-${encodeURIComponent(item.code)}`}>{item.documentTitle}</Link>
          {item.address ? ` · ${item.address}` : item.para ? ` · para ${item.para}` : ''}
        </p>
      </header>
      <TextBeside item={item} />
      <ClassificationSection item={item} />
      <CoversSection item={item} />
      <ReportsSection item={item} />
      <ReviewFoot item={item} {...footer} />
    </>
  );
}

/** Mark reviewed, or, once reviewed, who did it and Take review back. Taking it back needs no confirm: marking it again undoes it. */
function ReviewFoot({ item, onSetReviewed, saving, saveError }: FooterProps) {
  const reviewed = item.reviewState === 'reviewed';
  return (
    <footer className="review-foot">
      {saveError && <p className="field-error" role="alert">{saveError}</p>}
      {reviewed ? <>
        <p className="muted">{reviewedSentence(item)}</p>
        <Button icon="refresh" onClick={() => onSetReviewed(item, false)} disabled={saving}>{saving ? 'Taking back…' : 'Take review back'}</Button>
      </> : <Button variant="primary" icon="check" onClick={() => onSetReviewed(item, true)} disabled={saving}>{saving ? 'Saving…' : 'Mark reviewed'}</Button>}
    </footer>
  );
}
