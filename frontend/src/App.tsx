import { Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './components/layout/AppShell';
import { useProfile } from './features/profile/profile';
import { DocumentsPage } from './pages/DocumentsPage';
import { FollowingPage } from './pages/FollowingPage';
import { HelpPage } from './pages/HelpPage';
import { ImpactNotePage } from './pages/ImpactNotePage';
import { ObligationsPage } from './pages/ObligationsPage';
import { OverviewPage } from './pages/OverviewPage';
import { PenaltiesPage } from './pages/PenaltiesPage';
import { ReaderPage } from './pages/ReaderPage';
import { SearchPage } from './pages/SearchPage';
import { SetupPage } from './pages/SetupPage';
import { AccuracyPage } from './pages/AccuracyPage';
import { AdminAccuracyPage } from './pages/admin/AdminAccuracyPage';
import { AdminActivityPage } from './pages/admin/AdminActivityPage';
import { AdminAmendmentsPage } from './pages/admin/AdminAmendmentsPage';
import { AdminChecksPage } from './pages/admin/AdminChecksPage';
import { AdminCompletenessPage } from './pages/admin/AdminCompletenessPage';
import { AdminDocumentEditPage } from './pages/admin/AdminDocumentEditPage';
import { AdminDocumentsPage } from './pages/admin/AdminDocumentsPage';
import { AdminHowItWorksPage } from './pages/admin/AdminHowItWorksPage';
import { AdminInboxPage } from './pages/admin/AdminInboxPage';
import { AdminJobsPage } from './pages/admin/AdminJobsPage';
import { AdminLayout } from './pages/admin/AdminLayout';
import { AdminReportsPage } from './pages/admin/AdminReportsPage';
import { AdminReturnsPage } from './pages/admin/AdminReturnsPage';
import { AdminReviewPage } from './pages/admin/AdminReviewPage';
import { AdminSuccessorsPage } from './pages/admin/AdminSuccessorsPage';
import { CrosswalkPage } from './pages/CrosswalkPage';
import { DigestActionPage, DigestResultPage } from './pages/DigestPages';
import { ReportStatusPage } from './pages/ReportStatusPage';
import { ReturnsPage } from './pages/ReturnsPage';
import { TermsPage } from './pages/TermsPage';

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
        <Route path="following" element={<FollowingPage />} />
        <Route path="documents" element={<DocumentsPage />} />
        <Route path="documents/:code" element={<ReaderPage />} />
        <Route path="documents/:code/impact" element={<ImpactNotePage />} />
        <Route path="obligations" element={<ObligationsPage />} />
        <Route path="returns" element={<ReturnsPage />} />
        <Route path="crosswalk" element={<CrosswalkPage />} />
        <Route path="digest/confirm" element={<DigestActionPage action="confirm" />} />
        <Route path="digest/stop" element={<DigestActionPage action="stop" />} />
        <Route path="digest/confirmed" element={<DigestResultPage page="confirmed" />} />
        <Route path="digest/stopped" element={<DigestResultPage page="stopped" />} />
        <Route path="penalties" element={<PenaltiesPage />} />
        <Route path="search" element={<SearchPage />} />
        <Route path="help" element={<HelpPage />} />
        <Route path="terms" element={<TermsPage />} />
        <Route path="accuracy" element={<AccuracyPage />} />
        <Route path="reports/:token" element={<ReportStatusPage />} />
        <Route path="admin" element={<AdminLayout />}>
          <Route index element={<AdminDocumentsPage />} />
          <Route path="inbox" element={<AdminInboxPage />} />
          <Route path="activity" element={<AdminActivityPage />} />
          <Route path="review" element={<AdminReviewPage />} />
          <Route path="checks" element={<AdminChecksPage />} />
          <Route path="reports" element={<AdminReportsPage />} />
          <Route path="returns" element={<AdminReturnsPage />} />
          <Route path="amendments" element={<AdminAmendmentsPage />} />
          <Route path="successors" element={<AdminSuccessorsPage />} />
          <Route path="accuracy" element={<AdminAccuracyPage />} />
          <Route path="jobs" element={<AdminJobsPage />} />
          <Route path="how-it-works" element={<AdminHowItWorksPage />} />
          <Route path="documents/:code" element={<AdminDocumentEditPage />} />
          <Route path="documents/:code/completeness" element={<AdminCompletenessPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
