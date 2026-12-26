import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './components/layout/AppShell';
import { useProfile } from './features/profile/profile';
import { DocumentsPage } from './pages/DocumentsPage';
import { HelpPage } from './pages/HelpPage';
import { ImpactNotePage } from './pages/ImpactNotePage';
import { ObligationsPage } from './pages/ObligationsPage';
import { OverviewPage } from './pages/OverviewPage';
import { PenaltiesPage } from './pages/PenaltiesPage';
import { ReaderPage } from './pages/ReaderPage';
import { SearchPage } from './pages/SearchPage';
import { SetupPage } from './pages/SetupPage';
import { AdminActivityPage } from './pages/admin/AdminActivityPage';
import { AdminDocumentEditPage } from './pages/admin/AdminDocumentEditPage';
import { AdminDocumentsPage } from './pages/admin/AdminDocumentsPage';
import { AdminInboxPage } from './pages/admin/AdminInboxPage';
import { AdminLayout } from './pages/admin/AdminLayout';

function Home() {
  const { profile } = useProfile();
  return <Navigate to={profile?.entityType ? '/overview' : '/setup'} replace />;
}

export function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<Home />} />
        <Route path="setup" element={<SetupPage />} />
        <Route path="overview" element={<OverviewPage />} />
        <Route path="documents" element={<DocumentsPage />} />
        <Route path="documents/:code" element={<ReaderPage />} />
        <Route path="documents/:code/impact" element={<ImpactNotePage />} />
        <Route path="obligations" element={<ObligationsPage />} />
        <Route path="penalties" element={<PenaltiesPage />} />
        <Route path="search" element={<SearchPage />} />
        <Route path="help" element={<HelpPage />} />
        <Route path="admin" element={<AdminLayout />}>
          <Route index element={<AdminDocumentsPage />} />
          <Route path="inbox" element={<AdminInboxPage />} />
          <Route path="activity" element={<AdminActivityPage />} />
          <Route path="documents/:code" element={<AdminDocumentEditPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
