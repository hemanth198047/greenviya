import { HomeExtras, SpaceSection } from './Extras';
import { WeeklyBriefing } from './Knowledge';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { DueList } from '../DueList';
import type { Dashboard, Profile } from '../types';
import { State, date, useLoad } from '../ui';
import { ProfileForm } from './ProfileForm';
import { t } from '../i18n';
import { rain, temp } from '../units';

export function Onboarding({ onDone }: { onDone: () => void }) {
  const { data, error } = useLoad(() => api<Profile>('/me'));
  return (
    <>
      <h1>{t('Tell us about your space')}</h1>
      <p className="muted">{t('This shapes your starting plan. You can change it later.')}</p>
      <State data={data} error={error}>{() => <ProfileForm profile={data!} submit="Create my plan" onSaved={onDone} />}</State>
      <SpaceSection />
    </>
  );
}

export function HomePage() {
  const { data, error, reload } = useLoad(() => api<Dashboard>('/dashboard'));
  const plan = useLoad(() => api<{ steps: string[] }>('/me/starting-plan'));
  // Families, organisations and professionals see their own things before the daily care list.
  const me = useLoad(() => api<{ personas: string }>('/me'), []);
  const leads = /child|kid|parent|teacher|organi|company|csr|school|society|apartment|nursery|landscap|professional|consult|farmer/i.test(me.data?.personas ?? '');
  const hour = new Date().getHours();
  const greeting = hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening';
  return (
    <State data={data} error={error}>{() => {
      const d = data!;
      const w = d.weather;
      return (
        <>
          <h1>{greeting}, {d.displayName}</h1>
          {!d.onboarded && <p className="banner"><Link to="/onboarding">{t('Finish setting up')}</Link>{' '}{t('to get a plan for your space.')}</p>}
          <div className="stats">
            <div><b>{d.stats.gardens}</b><span>{t('Gardens')}</span></div>
            <div><b>{d.stats.plants}</b><span>{t('Living plants')}</span></div>
            <div><b>{d.stats.careLast30Days}</b><span>{t('Care actions, 30 days')}</span></div>
            <div><b>{d.due.length}</b><span>{t('Due today')}</span></div>
          </div>
          {leads && <HomeExtras />}
          <section><h2>{t('Today')}</h2><DueList items={d.due} onChange={reload} /></section>
          <WeeklyBriefing />
          <section>
            <h2>{t('Weather')}</h2>
            {w.alerts.map((a) => <p key={a.type + a.date} className="banner warn">{date(a.date)}: {a.message}</p>)}
            {w.forecast ? (
              <div className="stats">
                {w.forecast.days.slice(0, 4).map((day) => (
                  <div key={day.date}><b>{temp(day.maxC ?? 0)}</b><span>{date(day.date)} · {rain(day.rainMm ?? 0)}</span></div>
                ))}
              </div>
            ) : (
              <p className="muted">{w.status === 'NOT_CONFIGURED' ? 'Weather is not configured on this server.' : w.status === 'NO_LOCATION' ? 'Add your location in Settings to see the forecast.' : 'Weather is unavailable right now.'}</p>
            )}
            {w.attribution && <small className="muted">{w.attribution}{w.status === 'STALE' && ' · showing an older forecast'}</small>}
          </section>
          {!leads && <HomeExtras />}
          {plan.data && d.stats.plants === 0 && (
            <section><h2>{t('Your starting plan')}</h2><ol>{plan.data.steps.map((s) => <li key={s}>{s}</li>)}</ol><Link className="button" to="/gardens">{t('Create a garden')}</Link></section>
          )}
        </>
      );
    }}</State>
  );
}
