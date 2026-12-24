import { Link } from 'react-router-dom';
import { api } from '../api';
import { DueList } from '../DueList';
import type { Dashboard, Profile } from '../types';
import { State, date, useLoad } from '../ui';
import { ProfileForm } from './ProfileForm';

export function Onboarding({ onDone }: { onDone: () => void }) {
  const { data, error } = useLoad(() => api<Profile>('/me'));
  return (
    <>
      <h1>Tell us about your space</h1>
      <p className="muted">This shapes your starting plan. You can change it later.</p>
      <State data={data} error={error}>{() => <ProfileForm profile={data!} submit="Create my plan" onSaved={onDone} />}</State>
    </>
  );
}

export function HomePage() {
  const { data, error, reload } = useLoad(() => api<Dashboard>('/dashboard'));
  const plan = useLoad(() => api<{ steps: string[] }>('/me/starting-plan'));
  const hour = new Date().getHours();
  const greeting = hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening';
  return (
    <State data={data} error={error}>{() => {
      const d = data!;
      const w = d.weather;
      return (
        <>
          <h1>{greeting}, {d.displayName}</h1>
          {!d.onboarded && <p className="banner"><Link to="/onboarding">Finish setting up</Link> to get a plan for your space.</p>}
          <div className="stats">
            <div><b>{d.stats.gardens}</b><span>Gardens</span></div>
            <div><b>{d.stats.plants}</b><span>Living plants</span></div>
            <div><b>{d.stats.careLast30Days}</b><span>Care actions, 30 days</span></div>
            <div><b>{d.due.length}</b><span>Due today</span></div>
          </div>
          <section><h2>Today</h2><DueList items={d.due} onChange={reload} /></section>
          <section>
            <h2>Weather</h2>
            {w.alerts.map((a) => <p key={a.type + a.date} className="banner warn">{date(a.date)}: {a.message}</p>)}
            {w.forecast ? (
              <div className="stats">
                {w.forecast.days.slice(0, 4).map((day) => (
                  <div key={day.date}><b>{Math.round(day.maxC ?? 0)}°</b><span>{date(day.date)} · {Math.round(day.rainMm ?? 0)} mm</span></div>
                ))}
              </div>
            ) : (
              <p className="muted">{w.status === 'NOT_CONFIGURED' ? 'Weather is not configured on this server.' : w.status === 'NO_LOCATION' ? 'Add your location in Settings to see the forecast.' : 'Weather is unavailable right now.'}</p>
            )}
            {w.attribution && <small className="muted">{w.attribution}{w.status === 'STALE' && ' · showing an older forecast'}</small>}
          </section>
          {plan.data && d.stats.plants === 0 && (
            <section><h2>Your starting plan</h2><ol>{plan.data.steps.map((s) => <li key={s}>{s}</li>)}</ol><Link className="button" to="/gardens">Create a garden</Link></section>
          )}
        </>
      );
    }}</State>
  );
}
