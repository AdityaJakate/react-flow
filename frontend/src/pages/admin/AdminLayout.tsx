import { useState, type FormEvent } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api/admin';
import { Button, Card, ErrorState, Loading, PageHeader } from '../../components/ui';
import { ReportsNavLink } from '../../features/reports/ReportsNavLink';
import { usePageTitle } from '../../hooks/usePageTitle';

export function AdminLayout() {
  usePageTitle('Editors');
  const qc = useQueryClient();
  const me = useQuery({ queryKey: ['me'], queryFn: adminApi.me, retry: false });
  const logout = useMutation({ mutationFn: adminApi.logout, onSuccess: () => qc.invalidateQueries({ queryKey: ['me'] }) });
  if (me.isLoading) return <Loading />;
  if (!me.data?.signedIn) return <Login />;
  return (
    <>
      <PageHeader title="Editors" subtitle={`Signed in as ${me.data.username}`}
                  actions={<Button icon="logout" onClick={() => logout.mutate()}>Sign out</Button>} />
      <nav className="subnav" aria-label="Editors">
        <NavLink to="/admin" end>Documents</NavLink>
        <NavLink to="/admin/review">Review duties</NavLink>
        <NavLink to="/admin/checks">Second checks and audit</NavLink>
        <ReportsNavLink />
        <NavLink to="/admin/returns">Returns due dates</NavLink>
        <NavLink to="/admin/amendments">Amendments</NavLink>
        <NavLink to="/admin/successors">Where retired duties went</NavLink>
        <NavLink to="/admin/inbox">RBI inbox</NavLink>
        <NavLink to="/admin/activity">What people read</NavLink>
        <NavLink to="/admin/accuracy">Accuracy</NavLink>
        <NavLink to="/admin/jobs">Scheduled jobs</NavLink>
        <NavLink to="/admin/how-it-works">How it works</NavLink>
      </nav>
      <Outlet />
    </>
  );
}

function Login() {
  const qc = useQueryClient();
  const [u, setU] = useState('');
  const [p, setP] = useState('');
  const login = useMutation({ mutationFn: () => adminApi.login(u, p), onSuccess: () => qc.invalidateQueries({ queryKey: ['me'] }) });
  const submit = (e: FormEvent) => { e.preventDefault(); login.mutate(); };
  return (
    <div className="login">
      <Card title="Editor sign in">
        <form onSubmit={submit} className="stack">
          <label className="field"><span className="field-label">Username</span><input value={u} onChange={(e) => setU(e.target.value)} autoComplete="username" required /></label>
          <label className="field"><span className="field-label">Password</span><input type="password" value={p} onChange={(e) => setP(e.target.value)} autoComplete="current-password" required /></label>
          {login.error && <ErrorState error={login.error} />}
          <Button variant="primary" type="submit" disabled={login.isPending}>Sign in</Button>
          <p className="muted small">Visitors don't need an account. Only editors who add and update documents sign in.</p>
        </form>
      </Card>
    </div>
  );
}
