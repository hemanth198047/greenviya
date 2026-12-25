import { OrderSummaryPage, ProfilePage } from './pages/Shared';
import { AppealPage } from './pages/Open';
import { MessagesPage } from './pages/Social';
import { Suspense, lazy, useEffect, useRef, useState } from 'react';
import { NavLink, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { api, refreshSession, setSignedOutHandler, signOut } from './api';
import { AuthPage } from './pages/Auth';
import { GardenPage, GardensPage } from './pages/Gardens';
import { HomePage, Onboarding } from './pages/Home';
import { JournalPage, NotificationsPage, SettingsPage, TasksPage } from './pages/More';
import { PlantPage } from './pages/PlantPassport';
import { CompanionPage, IdentifyPage, ImpactPage, RecommendPage } from './pages/Smart';
import { CommunityPage, GroupPage } from './pages/Community';
import { ExitKids, KidsPage } from './pages/Kids';
import { DesignerPage } from './pages/Designer';
import { EncyclopediaPage, SpeciesDetailPage } from './pages/Encyclopedia';
import { GoalsPage } from './pages/Engage';
import { HelpPage } from './pages/Help';
import { ReviewsPage } from './pages/Restoration';
import { DeleteAccountPage, PrivacyPage, TermsPage } from './pages/Legal';
import { ResetPage, VerifyPage } from './pages/Recovery';
import { OfflinePage } from './OfflinePage';
import { clearOffline, hasOfflineData, sync } from './offline';
import { t } from './i18n';
import { setUnits } from './units';
import { clearCart } from './cart';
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
const CartPage = lazy(() => import('./pages/Trade').then((m) => ({ default: m.CartPage })));
const QuotesPage = lazy(() => import('./pages/Trade').then((m) => ({ default: m.QuotesPage })));
const MarketPage = lazy(() => market().then((m) => ({ default: m.MarketPage })));
const BusinessPage = lazy(() => market().then((m) => ({ default: m.BusinessPage })));
const OrdersPage = lazy(() => market().then((m) => ({ default: m.OrdersPage })));
const SellingPage = lazy(() => market().then((m) => ({ default: m.SellingPage })));
const AdminPage = lazy(() => import('./pages/Admin').then((m) => ({ default: m.AdminPage })));

// Menu entries an administrator can switch off. The server refuses their requests as well.
const FEATURE: Record<string, string> = { '/community': 'community', '/messages': 'community', '/market': 'market', '/projects': 'projects', '/organizations': 'organizations', '/places': 'places', '/biodiversity': 'biodiversity', '/companion': 'ai', '/identify': 'ai' };
const NAV = [['/', 'Home'], ['/gardens', 'My Garden'], ['/tasks', 'Tasks'], ['/explore', 'Explore'], ['/identify', 'Identify'], ['/grow', 'What to grow'], ['/companion', 'Companion'], ['/community', 'Community'], ['/messages', 'Messages'], ['/projects', 'Projects'], ['/organizations', 'Organisations'], ['/market', 'Market'], ['/places', 'Places'], ['/biodiversity', 'Biodiversity'], ['/learn', 'Learn'], ['/impact', 'My Impact'], ['/journal', 'Journal'], ['/goals', 'Badges'], ['/help', 'Help'], ['/notifications', 'Alerts'], ['/settings', 'Settings']];

export function App() {
  const [auth, setAuth] = useState<'checking' | 'in' | 'out'>('checking');
  const nav = useNavigate();
  const { pathname } = useLocation();
  const first = useRef(true);
  // Name each page, and move reading focus to it after navigation as a full page load would.
  useEffect(() => {
    const entry = NAV.find(([to]) => to !== '/' && pathname.startsWith(to));
    document.title = entry ? `${t(entry[1])} · Greenviya` : 'Greenviya';
    if (first.current) { first.current = false; return; }
    document.getElementById('content')?.focus();
  }, [pathname]);
  const [admin, setAdmin] = useState(false);
  const [expert, setExpert] = useState(false);
  const [off, setOff] = useState<string[]>([]);
  useEffect(() => { api<{ disabledFeatures: string[] }>('/config/public').then((c) => setOff(c.disabledFeatures)).catch(() => {}); }, [auth]);
  const [kids, setKids] = useState(() => localStorage.getItem('gv-kids') === '1');
  const childMode = (on: boolean) => { if (on) localStorage.setItem('gv-kids', '1'); else localStorage.removeItem('gv-kids'); setKids(on); };
  useEffect(() => {
    if (auth !== 'in') return;
    const run = () => { sync().catch(() => {}); };
    run();
    window.addEventListener('online', run);
    return () => window.removeEventListener('online', run);
  }, [auth]);
  useEffect(() => {
    if (auth !== 'in') { setAdmin(false); return; }
    api<{ units: string }>('/me').then((p) => setUnits(p.units)).catch(() => {});
    api<{ admin: boolean; expert: boolean }>('/me/id').then((m) => { setAdmin(m.admin); setExpert(m.expert); }).catch(() => {});
    api<string[]>('/me/roles').then((r) => { if (r.length) setAdmin(true); }).catch(() => {});
  }, [auth]);
  useEffect(() => {
    setSignedOutHandler(() => setAuth('out'));
    refreshSession().then((ok) => setAuth(ok ? 'in' : 'out'));
  }, []);
  if (location.pathname === '/privacy') return <PrivacyPage />;
  if (location.pathname === '/terms') return <TermsPage />;
  if (location.pathname === '/delete-account') return <DeleteAccountPage />;
  if (location.pathname === '/reset') return <ResetPage />;
  if (location.pathname === '/verify') return <VerifyPage />;
  if (auth === 'checking') return <p className="muted center" role="status">{t('Loading…')}</p>;
  if (auth === 'out') {
    if (!navigator.onLine && hasOfflineData() && !kids) return <OfflinePage />;
    // Signing in with the password also ends children's mode.
    return <AuthPage onDone={() => { childMode(false); setAuth('in'); }} />;
  }
  if (kids) return <main className="auth"><KidsPage /><ExitKids onExit={() => childMode(false)} /></main>;
  return (
    <div className="shell">
      <a className="skip" href="#content">{t('Skip to content')}</a>
      <nav aria-label={t('Main')}>
        <span className="brand">Greenviya</span>
        {NAV.filter(([to]) => !off.includes(FEATURE[to] ?? '')).map(([to, name]) => <NavLink key={to} to={to} end={to === '/'}>{t(name)}</NavLink>)}
        {expert && <NavLink to="/reviews">{t('Expert review')}</NavLink>}
        {admin && <NavLink to="/admin">{t('Admin')}</NavLink>}
      </nav>
      <main id="content" tabIndex={-1}>
        <Suspense fallback={<p className="muted" role="status">{t('Loading…')}</p>}>
        <Routes>
          <Route path="/appeal" element={<AppealPage />} />
          <Route path="/people/:id" element={<AdultGate><ProfilePage /></AdultGate>} />
          <Route path="/orders/:id/summary" element={<AdultGate><OrderSummaryPage /></AdultGate>} />
          <Route path="/" element={<HomePage />} />
          <Route path="/onboarding" element={<Onboarding onDone={() => nav('/')} />} />
          <Route path="/gardens" element={<GardensPage />} />
          <Route path="/gardens/:id" element={<GardenPage />} />
          <Route path="/plants/:id" element={<PlantPage />} />
          <Route path="/tasks" element={<TasksPage />} />
          <Route path="/explore" element={<EncyclopediaPage />} />
          <Route path="/explore/:id" element={<SpeciesDetailPage />} />
          <Route path="/gardens/:id/designer" element={<DesignerPage />} />
          <Route path="/identify" element={<IdentifyPage />} />
          <Route path="/grow" element={<RecommendPage />} />
          <Route path="/companion" element={<CompanionPage />} />
          <Route path="/impact" element={<ImpactPage />} />
          <Route path="/community" element={<AdultGate><CommunityPage /></AdultGate>} />
          <Route path="/community/:id" element={<AdultGate><GroupPage /></AdultGate>} />
          <Route path="/messages" element={<AdultGate><MessagesPage /></AdultGate>} />
          <Route path="/places" element={<AdultGate><PlacesPage /></AdultGate>} />
          <Route path="/biodiversity" element={<AdultGate><ObservationsPage /></AdultGate>} />
          <Route path="/projects" element={<AdultGate><ProjectsPage /></AdultGate>} />
          <Route path="/projects/:id" element={<AdultGate><ProjectPage /></AdultGate>} />
          <Route path="/volunteering" element={<AdultGate><VolunteeringPage /></AdultGate>} />
          <Route path="/organizations" element={<AdultGate><OrganizationsPage /></AdultGate>} />
          <Route path="/organizations/:id" element={<AdultGate><OrganizationPage /></AdultGate>} />
          <Route path="/market" element={<AdultGate><MarketPage /></AdultGate>} />
          <Route path="/market/:id" element={<AdultGate><BusinessPage /></AdultGate>} />
          <Route path="/cart" element={<AdultGate><CartPage /></AdultGate>} />
          <Route path="/quotes" element={<AdultGate><QuotesPage /></AdultGate>} />
          <Route path="/orders" element={<AdultGate><OrdersPage /></AdultGate>} />
          <Route path="/selling" element={<AdultGate><SellingPage /></AdultGate>} />
          <Route path="/reviews" element={<ReviewsPage />} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="/learn" element={<AcademyPage />} />
          <Route path="/learn/:id" element={<CoursePage />} />
          <Route path="/kids" element={<KidsPage onStartKidsMode={() => childMode(true)} />} />
          <Route path="/goals" element={<GoalsPage />} />
          <Route path="/help" element={<HelpPage />} />
          <Route path="/journal" element={<JournalPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/settings" element={<SettingsPage onSignOut={async () => { clearOffline(); clearCart(); await signOut(); nav('/'); setAuth('out'); }} />} />
          <Route path="*" element={<Empty title={t('Page not found')} />} />
        </Routes>
        </Suspense>
      </main>
    </div>
  );
}
