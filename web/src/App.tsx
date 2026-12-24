import { Suspense, lazy, useEffect, useState } from 'react';
import { NavLink, Route, Routes, useNavigate } from 'react-router-dom';
import { api, refreshSession, setSignedOutHandler, signOut } from './api';
import { AuthPage } from './pages/Auth';
import { GardenPage, GardensPage } from './pages/Gardens';
import { HomePage, Onboarding } from './pages/Home';
import { JournalPage, NotificationsPage, SettingsPage, SpeciesPage, TasksPage } from './pages/More';
import { PlantPage } from './pages/PlantPassport';
import { CompanionPage, IdentifyPage, ImpactPage, RecommendPage } from './pages/Smart';
import { CommunityPage, GroupPage } from './pages/Community';
import { KidsPage } from './pages/Kids';
import { AcademyPage, CoursePage } from './pages/Learn';
import { AdultGate } from './pages/AdultGate';
import { OrganizationPage, OrganizationsPage } from './pages/Organizations';
import { Empty } from './ui';

// Loaded on demand so the map library is not part of the first download.
const PlacesPage = lazy(() => import('./pages/Nature').then((m) => ({ default: m.PlacesPage })));
const ObservationsPage = lazy(() => import('./pages/Nature').then((m) => ({ default: m.ObservationsPage })));

const ProjectsPage = lazy(() => import('./pages/Projects').then((m) => ({ default: m.ProjectsPage })));
const ProjectPage = lazy(() => import('./pages/Projects').then((m) => ({ default: m.ProjectPage })));
const VolunteeringPage = lazy(() => import('./pages/Volunteering').then((m) => ({ default: m.VolunteeringPage })));

const market = () => import('./pages/Market');
const MarketPage = lazy(() => market().then((m) => ({ default: m.MarketPage })));
const BusinessPage = lazy(() => market().then((m) => ({ default: m.BusinessPage })));
const OrdersPage = lazy(() => market().then((m) => ({ default: m.OrdersPage })));
const SellingPage = lazy(() => market().then((m) => ({ default: m.SellingPage })));
const AdminPage = lazy(() => import('./pages/Admin').then((m) => ({ default: m.AdminPage })));

const NAV = [['/', 'Home'], ['/gardens', 'My Garden'], ['/tasks', 'Tasks'], ['/explore', 'Explore'], ['/identify', 'Identify'], ['/grow', 'What to grow'], ['/companion', 'Companion'], ['/community', 'Community'], ['/projects', 'Projects'], ['/organizations', 'Organisations'], ['/market', 'Market'], ['/places', 'Places'], ['/biodiversity', 'Biodiversity'], ['/learn', 'Learn'], ['/impact', 'My Impact'], ['/journal', 'Journal'], ['/notifications', 'Alerts'], ['/settings', 'Settings']];

export function App() {
  const [auth, setAuth] = useState<'checking' | 'in' | 'out'>('checking');
  const nav = useNavigate();
  const [admin, setAdmin] = useState(false);
  useEffect(() => {
    if (auth !== 'in') { setAdmin(false); return; }
    api<{ admin: boolean }>('/me/id').then((m) => setAdmin(m.admin)).catch(() => {});
  }, [auth]);
  useEffect(() => {
    setSignedOutHandler(() => setAuth('out'));
    refreshSession().then((ok) => setAuth(ok ? 'in' : 'out'));
  }, []);
  if (auth === 'checking') return <p className="muted center" role="status">Loading…</p>;
  if (auth === 'out') return <AuthPage onDone={() => setAuth('in')} />;
  return (
    <div className="shell">
      <nav aria-label="Main">
        <span className="brand">Greenviya</span>
        {NAV.map(([to, name]) => <NavLink key={to} to={to} end={to === '/'}>{name}</NavLink>)}
        {admin && <NavLink to="/admin">Admin</NavLink>}
      </nav>
      <main>
        <Suspense fallback={<p className="muted" role="status">Loading…</p>}>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/onboarding" element={<Onboarding onDone={() => nav('/')} />} />
          <Route path="/gardens" element={<GardensPage />} />
          <Route path="/gardens/:id" element={<GardenPage />} />
          <Route path="/plants/:id" element={<PlantPage />} />
          <Route path="/tasks" element={<TasksPage />} />
          <Route path="/explore" element={<SpeciesPage />} />
          <Route path="/identify" element={<IdentifyPage />} />
          <Route path="/grow" element={<RecommendPage />} />
          <Route path="/companion" element={<CompanionPage />} />
          <Route path="/impact" element={<ImpactPage />} />
          <Route path="/community" element={<AdultGate><CommunityPage /></AdultGate>} />
          <Route path="/community/:id" element={<AdultGate><GroupPage /></AdultGate>} />
          <Route path="/places" element={<AdultGate><PlacesPage /></AdultGate>} />
          <Route path="/biodiversity" element={<AdultGate><ObservationsPage /></AdultGate>} />
          <Route path="/projects" element={<AdultGate><ProjectsPage /></AdultGate>} />
          <Route path="/projects/:id" element={<AdultGate><ProjectPage /></AdultGate>} />
          <Route path="/volunteering" element={<AdultGate><VolunteeringPage /></AdultGate>} />
          <Route path="/organizations" element={<AdultGate><OrganizationsPage /></AdultGate>} />
          <Route path="/organizations/:id" element={<AdultGate><OrganizationPage /></AdultGate>} />
          <Route path="/market" element={<AdultGate><MarketPage /></AdultGate>} />
          <Route path="/market/:id" element={<AdultGate><BusinessPage /></AdultGate>} />
          <Route path="/orders" element={<AdultGate><OrdersPage /></AdultGate>} />
          <Route path="/selling" element={<AdultGate><SellingPage /></AdultGate>} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="/learn" element={<AcademyPage />} />
          <Route path="/learn/:id" element={<CoursePage />} />
          <Route path="/kids" element={<KidsPage />} />
          <Route path="/journal" element={<JournalPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/settings" element={<SettingsPage onSignOut={async () => { await signOut(); nav('/'); setAuth('out'); }} />} />
          <Route path="*" element={<Empty title="Page not found" />} />
        </Routes>
        </Suspense>
      </main>
    </div>
  );
}
