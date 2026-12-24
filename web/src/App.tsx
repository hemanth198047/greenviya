import { useEffect, useState } from 'react';
import { NavLink, Route, Routes, useNavigate } from 'react-router-dom';
import { refreshSession, setSignedOutHandler, signOut } from './api';
import { AuthPage } from './pages/Auth';
import { GardenPage, GardensPage } from './pages/Gardens';
import { HomePage, Onboarding } from './pages/Home';
import { JournalPage, NotificationsPage, SettingsPage, SpeciesPage, TasksPage } from './pages/More';
import { PlantPage } from './pages/PlantPassport';
import { CompanionPage, IdentifyPage, ImpactPage, RecommendPage } from './pages/Smart';
import { Empty } from './ui';

const NAV = [['/', 'Home'], ['/gardens', 'My Garden'], ['/tasks', 'Tasks'], ['/explore', 'Explore'], ['/identify', 'Identify'], ['/grow', 'What to grow'], ['/companion', 'Companion'], ['/impact', 'My Impact'], ['/journal', 'Journal'], ['/notifications', 'Alerts'], ['/settings', 'Settings']];

export function App() {
  const [auth, setAuth] = useState<'checking' | 'in' | 'out'>('checking');
  const nav = useNavigate();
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
      </nav>
      <main>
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
          <Route path="/journal" element={<JournalPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/settings" element={<SettingsPage onSignOut={async () => { await signOut(); nav('/'); setAuth('out'); }} />} />
          <Route path="*" element={<Empty title="Page not found" />} />
        </Routes>
      </main>
    </div>
  );
}
