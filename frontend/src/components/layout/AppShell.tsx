import { useEffect, useState, type FormEvent } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { useProfile } from '../../features/profile/profile';
import { Icon, type IconName } from '../ui';

const NAV: { to: string; label: string; icon: IconName }[] = [
  { to: '/overview', label: 'Overview', icon: 'home' },
  { to: '/documents', label: 'Documents', icon: 'docs' },
  { to: '/obligations', label: 'Obligations', icon: 'check' },
  { to: '/penalties', label: 'Penalties', icon: 'scale' },
  { to: '/setup', label: 'Your entity', icon: 'user' },
  { to: '/help', label: 'Help', icon: 'help' },
];

function useTheme() {
  const [dark, setDark] = useState(() => document.documentElement.dataset.theme === 'dark');
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    localStorage.setItem('rbi.theme', dark ? 'dark' : 'light');
  }, [dark]);
  return [dark, setDark] as const;
}

export function AppShell() {
  const [dark, setDark] = useTheme();
  const { profile } = useProfile();
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const typeName = meta.data?.entityTypes.find((t) => t.code === profile?.entityType)?.name;
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const submit = (e: FormEvent) => { e.preventDefault(); if (q.trim()) navigate(`/search?q=${encodeURIComponent(q.trim())}`); };

  // On a phone these two sit in the top bar, because the bottom menu only has room for five labelled items.
  const tools = (
    <>
      <button type="button" className="rail-item" onClick={() => setDark(!dark)} aria-label={dark ? 'Light mode' : 'Dark mode'}>
        <Icon name={dark ? 'sun' : 'moon'} size={18} />
        <span className="rail-tip" role="tooltip">{dark ? 'Light mode' : 'Dark mode'}</span>
      </button>
      <NavLink to="/admin" className={({ isActive }) => `rail-item ${isActive ? 'is-active' : ''}`} aria-label="Editors">
        <Icon name="settings" size={18} />
        <span className="rail-tip" role="tooltip">Editors</span>
      </NavLink>
    </>
  );

  return (
    <div className="shell">
      <nav className="rail" aria-label="Main">
        <NavLink to="/overview" className="rail-logo" aria-label="RBI Simplify home">
          <img src="/eqomply-logo.jpeg" alt="" width={36} height={36} />
        </NavLink>
        {NAV.map((n) => (
          <NavLink key={n.to} to={n.to} className={({ isActive }) => `rail-item ${isActive ? 'is-active' : ''} ${n.to === '/setup' ? 'rail-wide' : ''}`} aria-label={n.label}>
            <Icon name={n.icon} size={18} />
            <span className="rail-tip" role="tooltip">{n.label}</span>
          </NavLink>
        ))}
        <div className="rail-spacer" />
        <div className="rail-wide">{tools}</div>
      </nav>
      <div className="main">
        <header className="topbar">
          <div className="brand">RBI Simplify<span className="brand-sub">by eQomply</span></div>
          <form className="search-box top-search" onSubmit={submit} role="search">
            <Icon name="search" size={14} />
            <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search directions, circulars, paragraphs" aria-label="Search" />
          </form>
          <NavLink to="/setup" className="profile-chip" title="Change your entity">
            <Icon name="user" size={14} />
            {typeName
              ? <span><span className="wide-only">{typeName}</span><span className="narrow-only">{profile?.entityType}</span>{profile?.layer ? ` · ${profile.layer}` : ''}</span>
              : <span><span className="wide-only">Choose your entity type</span><span className="narrow-only">Your entity</span></span>}
          </NavLink>
          <div className="top-tools">{tools}</div>
        </header>
        <main className="content"><Outlet /></main>
        <footer className="foot">
          Built from public RBI pages. Always check the text on <a href="https://www.rbi.org.in" target="_blank" rel="noopener noreferrer">rbi.org.in</a> before acting. Summaries are plain-language aids, not legal advice.
        </footer>
      </div>
    </div>
  );
}
