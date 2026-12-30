import { useEffect, useState, type FormEvent, type MouseEvent } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { useProfile } from '../../features/profile/profile';
import { ScopeSwitch, SCOPED_PATHS } from '../../features/scope/ScopeSwitch';
import { useScope } from '../../features/scope/scope';
import { IndependenceLine, SITE_INDEPENDENCE } from '../IndependenceLine';
import { Icon, LiveRegionProvider, Toaster, type IconName } from '../ui';

/** `also`: pages without a rail item of their own that light this one up. */
const NAV: { to: string; label: string; icon: IconName; also?: string[] }[] = [
  { to: '/overview', label: 'Overview', icon: 'home', also: ['/following'] },
  { to: '/documents', label: 'Documents', icon: 'docs', also: ['/crosswalk'] },
  { to: '/obligations', label: 'Obligations', icon: 'check', also: ['/returns'] },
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

/** Moves the keyboard to the page itself without changing the address, which may already point at a paragraph. */
function skipToContent(e: MouseEvent<HTMLAnchorElement>) {
  e.preventDefault();
  document.getElementById('main')?.focus();
}

export function AppShell() {
  const [dark, setDark] = useTheme();
  const { profile } = useProfile();
  const meta = useQuery({ queryKey: ['meta'], queryFn: api.meta, staleTime: 3600_000 });
  const typeName = meta.data?.entityTypes.find((t) => t.code === profile?.entityType)?.name;
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const { link } = useScope();
  // Links to the pages the scope changes keep it, so All stays All from page to page.
  const navTo = (to: string) => (SCOPED_PATHS.includes(to) ? link(to) : to);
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
    <LiveRegionProvider>
      <div className="shell">
        <a href="#main" className="skip-link" onClick={skipToContent}>Skip to content</a>
        <nav className="rail" aria-label="Main">
          <NavLink to={navTo('/overview')} className="rail-logo" aria-label="RBI Simplify home">
            <img src="/eqomply-logo.jpeg" alt="" width={36} height={36} />
          </NavLink>
          {NAV.map((n) => (
            <NavLink key={n.to} to={navTo(n.to)} aria-label={n.label}
                     className={({ isActive }) => `rail-item ${isActive || n.also?.some((p) => pathname.startsWith(p)) ? 'is-active' : ''} ${n.to === '/setup' ? 'rail-wide' : ''}`}>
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
            <ScopeSwitch />
            <NavLink to="/setup" className="profile-chip" title="Change your entity">
              <Icon name="user" size={14} />
              {typeName
                ? <span><span className="wide-only">{typeName}</span><span className="narrow-only">{profile?.entityType}</span>{profile?.layer ? ` · ${profile.layer}` : ''}</span>
                : <span><span className="wide-only">Choose your entity type</span><span className="narrow-only">Your entity</span></span>}
            </NavLink>
            <div className="top-tools">{tools}</div>
          </header>
          <main className="content" id="main" tabIndex={-1}><Outlet /></main>
          <footer className="foot">
            <IndependenceLine readOn={meta.data?.rbiTextReadOn} />
            <p className="independence">{SITE_INDEPENDENCE}</p>
            <p className="foot-links"><Link to="/accuracy">How accurate is RBI Simplify?</Link></p>
          </footer>
        </div>
      </div>
      <Toaster />
    </LiveRegionProvider>
  );
}
