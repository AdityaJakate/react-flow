import { useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type ReviewItem } from '../../api/admin';
import { Button, ErrorState, Loading } from '../../components/ui';
import { ClassificationSection, CoversSection, ReportsSection, TextBeside } from './ReviewSections';
import { reviewKeys } from './useReviewMutation';

type Props = {
  code: string;
  onBack: () => void;
  onMarkReviewed: (item: ReviewItem) => void;
  marking: boolean;
  markError?: string;
};

/** One duty to check: RBI's text beside the AI's, the fixes an editor can make, the reports, and Mark reviewed. */
export function ReviewDetail({ code, onBack, onMarkReviewed, marking, markError }: Props) {
  const q = useQuery({ queryKey: reviewKeys.item(code), queryFn: () => adminApi.reviewItem(code) });
  return (
    <div className="review-detail">
      <Button size="sm" variant="ghost" icon="chevronLeft" className="review-back" onClick={onBack}>Back to the queue</Button>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} />
        : <DetailBody key={code} item={q.data!} onMarkReviewed={onMarkReviewed} marking={marking} markError={markError} />}
    </div>
  );
}

function DetailBody({ item, onMarkReviewed, marking, markError }: Omit<Props, 'code' | 'onBack'> & { item: ReviewItem }) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => heading.current?.focus(), []);
  const reviewed = item.reviewState === 'reviewed';
  return (
    <>
      <header className="review-head">
        <h2 ref={heading} tabIndex={-1}>{item.title} <span className="mono muted">{item.code}</span></h2>
        <p className="small muted">
          <Link to={`/documents/${encodeURIComponent(item.documentCode)}?tab=obligations#ob-${encodeURIComponent(item.code)}`}>{item.documentTitle}</Link>
          {item.para ? ` · para ${item.para}` : ''}
        </p>
      </header>
      <TextBeside item={item} />
      <ClassificationSection item={item} />
      <CoversSection item={item} />
      <ReportsSection item={item} />
      <footer className="review-foot">
        {markError && <p className="field-error" role="alert">{markError}</p>}
        {reviewed ? <span className="muted">Already reviewed.</span>
          : <Button variant="primary" icon="check" onClick={() => onMarkReviewed(item)} disabled={marking}>{marking ? 'Saving…' : 'Mark reviewed'}</Button>}
      </footer>
    </>
  );
}
