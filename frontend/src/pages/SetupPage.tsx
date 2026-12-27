import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { EntityType, Profile } from '../api/types';
import { AnswerMatches } from '../components/AnswerMatches';
import { CoverageLine } from '../components/CoverageLine';
import { WEEKLY_EMAIL_ID } from '../features/digest/WeeklyEmailCard';
import { useDigestAvailability } from '../features/digest/useDigest';
import { ReviewCoverageLine } from '../features/review/ReviewCoverage';
import { useReviewCoverage } from '../features/review/useReviewCoverage';
import { Button, Card, DynamicForm, ErrorState, LinkButton, Loading, PageHeader, defaults, missingRequired, type FormValues } from '../components/ui';
import { shareLink, useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';
import { usePageTitle } from '../hooks/usePageTitle';

export const NOT_LOADED_NOTE = "Documents for this type aren't loaded yet. You'll see the full RBI list, each marked 'Not matched by your answers: check'.";

/** The answers saved for this type, without the type itself. */
function savedAnswers(profile: Profile | undefined, type: EntityType): FormValues {
  if (!profile || profile.entityType !== type.code) return {};
  const { entityType: _type, ...rest } = profile;
  return rest as FormValues;
}

export function SetupPage() {
  usePageTitle('Your entity');
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const { profile, setProfile } = useProfile();
  const [typeCode, setTypeCode] = useState<string | undefined>(profile?.entityType);
  const type: EntityType | undefined = meta.data?.entityTypes.find((t) => t.code === typeCode);
  const [values, setValues] = useState<FormValues>({});
  const [saved, setSaved] = useState(false);
  const [copied, setCopied] = useState(false);
  const navigate = useNavigate();
  const coverage = useReviewCoverage();

  useEffect(() => {
    if (type) setValues(defaults(type.attributeSchema, savedAnswers(profile, type)));
  }, [type, profile]);

  if (meta.isLoading) return <Loading />;
  if (meta.error) return <ErrorState error={meta.error} />;

  const missing = type ? missingRequired(type.attributeSchema, values) : [];
  /**
   * A first visit goes on to the overview, which is what "Show what applies to me" promises. Changing saved
   * answers stays here and shows what the new answers match, so the effect of each answer can be seen.
   */
  const save = () => {
    if (!type) return;
    const firstVisit = !profile?.entityType;
    setProfile({ entityType: type.code, ...values });
    if (firstVisit) navigate('/overview'); else setSaved(true);
  };
  const pick = (code: string) => { setTypeCode(code); setSaved(false); };

  return (
    <>
      <PageHeader title="Your entity" subtitle="Pick what kind of regulated entity you are and what you do. Your answers stay in this browser." />
      <Card title="1. Entity type">
        <div className="type-grid">
          {meta.data!.entityTypes.map((t) => (
            <button key={t.code} type="button" className={`type-card ${t.code === typeCode ? 'is-active' : ''}`} onClick={() => pick(t.code)}
                    aria-pressed={t.code === typeCode}>
              <span className="type-name">{t.name}</span>
              <span className="type-desc">{t.description}</span>
              <CoverageLine type={t} />
              <ReviewCoverageLine row={coverage.byType.get(t.code)} />
            </button>
          ))}
        </div>
      </Card>
      {type && (
        <Card title={`2. About your ${type.code}`}
              actions={profile?.entityType && <Button size="sm" variant="ghost" icon="share"
                onClick={async () => { await navigator.clipboard?.writeText(shareLink(profile)); setCopied(true); }}>{copied ? 'Link copied' : 'Copy share link'}</Button>}>
          {type.attributeSchema.fields.length === 0
            ? <p className="muted">There's nothing more to choose for this type yet.</p>
            : <DynamicForm schema={type.attributeSchema} values={values} onChange={(v) => { setValues(v); setSaved(false); }} />}
          {!type.loaded && <p className="note">{NOT_LOADED_NOTE}</p>}
          <div className="form-actions">
            {missing.length > 0 && <span className="muted">Still to choose: {missing.map((f) => f.label).join(', ')}</span>}
            {saved && <span className="muted" role="status">Saved in this browser.</span>}
            {saved && <LinkButton to="/overview">See your overview</LinkButton>}
            <Button variant="primary" className="setup-save" onClick={save} disabled={missing.length > 0}>Show what applies to me</Button>
          </div>
        </Card>
      )}
      {saved && type?.loaded && <SavedMatches />}
    </>
  );
}

/** The view for the profile just saved, as the card that says what the answers matched. */
function SavedMatches() {
  const view = useView();
  if (view.isLoading) return <Loading label="Matching your answers" />;
  if (view.error) return <ErrorState error={view.error} />;
  return <AnswerMatches documents={view.data?.documents ?? []} footer={<WeeklyEmailLink />} />;
}

/** Where the matches can come by email, when mail is set up here. */
function WeeklyEmailLink() {
  const digest = useDigestAvailability();
  return digest.data?.available ? <p className="small"><Link to={`/overview#${WEEKLY_EMAIL_ID}`}>Get these by email weekly</Link></p> : null;
}
