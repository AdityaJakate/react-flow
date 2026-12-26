import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import type { EntityType } from '../api/types';
import { shareLink, useProfile } from '../features/profile/profile';
import { Badge, Button, Card, DynamicForm, ErrorState, Loading, PageHeader, defaults, missingRequired, type FormValues } from '../components/ui';

export function SetupPage() {
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const { profile, setProfile } = useProfile();
  const navigate = useNavigate();
  const [typeCode, setTypeCode] = useState<string | undefined>(profile?.entityType);
  const type: EntityType | undefined = meta.data?.entityTypes.find((t) => t.code === typeCode);
  const [values, setValues] = useState<FormValues>({});
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!type) return;
    const { entityType: _ignored, ...rest } = profile && profile.entityType === type.code ? profile : { entityType: undefined };
    setValues(defaults(type.attributeSchema, rest as FormValues));
  }, [type, profile]);

  if (meta.isLoading) return <Loading />;
  if (meta.error) return <ErrorState error={meta.error} />;

  const missing = type ? missingRequired(type.attributeSchema, values) : [];
  const save = () => { if (!type) return; setProfile({ entityType: type.code, ...values }); navigate('/overview'); };

  return (
    <>
      <PageHeader title="Your entity" subtitle="Pick what kind of regulated entity you are. You'll then see only what applies to that type. Your answers are used only to work out what applies to you." />
      <Card title="1. Entity type">
        <div className="type-grid">
          {meta.data!.entityTypes.map((t) => (
            <button key={t.code} type="button" className={`type-card ${t.code === typeCode ? 'is-active' : ''}`} onClick={() => setTypeCode(t.code)}
                    aria-pressed={t.code === typeCode}>
              <span className="type-name">{t.name}</span>
              <span className="type-desc">{t.description}</span>
              {!t.loaded && <Badge>Documents not loaded yet</Badge>}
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
            : <DynamicForm schema={type.attributeSchema} values={values} onChange={setValues} />}
          {!type.loaded && <p className="note">Documents for this type aren't loaded yet. You'll see the full RBI list, marked as not checked for you.</p>}
          <div className="form-actions">
            {missing.length > 0 && <span className="muted">Still to choose: {missing.map((f) => f.label).join(', ')}</span>}
            <Button variant="primary" onClick={save} disabled={missing.length > 0}>Show what applies to me</Button>
          </div>
        </Card>
      )}
    </>
  );
}
