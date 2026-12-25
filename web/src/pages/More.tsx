import { PublicProfileSettings } from './Shared';
import { TwoStep } from './Security';
import { AiSettings, Timeline } from './Platform';
import { SpaceSection, ThemeChoice } from './Extras';
import { AnalyticsChoice } from './Social';
import { JournalSummary } from './Knowledge';
import { useState } from 'react';
import { api } from '../api';
import { DueList } from '../DueList';
import type { Due, Profile } from '../types';
import { Empty, Field, Form, State, date, label, text, today, useLoad } from '../ui';
import { AccountSection } from './Account';
import { BillingSection, EmailStatus } from './Account2';
import { ProfileForm } from './ProfileForm';
import { t as tr } from '../i18n';

interface Task { id: string; title: string; dueOn: string; completedAt: string | null }

export function TasksPage() {
  const week = useLoad(() => api<Due[]>('/care/due?days=7'));
  const tasks = useLoad(() => api<Task[]>('/tasks'));
  const [range, setRange] = useState(30);
  const end = new Date(Date.now() + range * 86400000).toISOString().slice(0, 10);
  const cal = useLoad(() => api<Due[]>(`/care/calendar?from=${today()}&to=${end}`), [range]);
  return (
    <>
      <h1>{tr('Tasks')}</h1>
      <section><h2>{tr('Plant care, next 7 days')}</h2><State data={week.data} error={week.error}>{() => <DueList items={week.data!} onChange={() => { week.reload(); cal.reload(); }} />}</State></section>
      <section><h2>{tr('My tasks')}</h2>
        <State data={tasks.data} error={tasks.error}>{() => tasks.data!.length ? (
          <ul className="list">{tasks.data!.map((t) => (
            <li key={t.id}><div><strong className={t.completedAt ? 'done' : ''}>{t.title}</strong><small>{date(t.dueOn)}</small></div>
              {!t.completedAt && <button onClick={async () => { await api(`/tasks/${t.id}/complete`, 'POST'); tasks.reload(); }}>{tr('Done')}</button>}</li>
          ))}</ul>
        ) : <Empty title={tr('No tasks')} />}</State>
        <Form submit={tr('Add task')} onSubmit={async (v) => { await api('/tasks', 'POST', v); tasks.reload(); }}>
          <div className="grid2"><Field label={tr('Task')}><input name="title" required /></Field><Field label={tr('Due')}><input name="dueOn" type="date" defaultValue={today()} required /></Field></div>
        </Form>
      </section>
      <section><h2>{tr('Calendar')}</h2>
        <div className="actions">{[[7, 'Week'], [30, 'Month'], [90, 'Season'], [365, 'Year']].map(([d, n]) => <button key={n} className={range === d ? '' : 'ghost'} onClick={() => setRange(d as number)}>{n}</button>)}</div>
        <p className="muted">{tr('Dates after the next one are estimates and move with what you record.')}</p>
        <State data={cal.data} error={cal.error}>{() => {
          const months = new Map<string, Due[]>();
          cal.data!.forEach((d) => { const m = d.dueOn.slice(0, 7); months.set(m, [...(months.get(m) ?? []), d]); });
          return <>{[...months].map(([m, items]) => <details key={m} open={range <= 30}><summary>{new Date(`${m}-01T00:00:00`).toLocaleDateString(undefined, { month: 'long', year: 'numeric' })} ({items.length})</summary>
            <ul className="list">{items.slice(0, 200).map((d, i) => <li key={i}><strong>{date(d.dueOn)}</strong><small>{label(d.careType)} {d.plantName} · {d.gardenName}</small></li>)}</ul></details>)}</>;
        }}</State>
      </section>
    </>
  );
}

interface Entry { id: string; entryDate: string; title: string; body: string; tags: string }

export function JournalPage() {
  const [q, setQ] = useState('');
  const { data, error, reload } = useLoad(() => api<Entry[]>(`/journal?q=${encodeURIComponent(q)}`), [q]);
  return (
    <>
      <h1>{tr('Nature journal')}</h1>
      <Form submit="Save entry" onSubmit={async (v) => { await api('/journal', 'POST', { entryDate: v.entryDate, title: v.title, body: v.body, tags: text(v.tags) }); reload(); }}>
        <div className="grid2"><Field label={tr('Title')}><input name="title" required /></Field><Field label={tr('Date')}><input name="entryDate" type="date" defaultValue={today()} required /></Field></div>
        <Field label={tr('What did you notice?')}><textarea name="body" required /></Field>
        <Field label={tr('Tags')}><input name="tags" /></Field>
      </Form>
      <input type="search" aria-label={tr('Search journal')} placeholder={tr('Search entries')} value={q} onChange={(e) => setQ(e.target.value)} />
      <State data={data} error={error}>{() => data!.length ? <ul className="list">{data!.map((e) => (
        <li key={e.id}><div><strong>{e.title}</strong><small>{date(e.entryDate)} {e.tags}</small><p>{e.body}</p></div>
          <button className="ghost" onClick={async () => { if (confirm('Delete this entry?')) { await api(`/journal/${e.id}`, 'DELETE'); reload(); } }}>{tr('Delete')}</button></li>
      ))}</ul> : <Empty title={tr('No entries yet')} />}</State>
      <JournalSummary />
      <Timeline />
    </>
  );
}

export function NotificationsPage() {
  const list = useLoad(() => api<{ id: string; title: string; body: string; readAt: string | null; createdAt: string }[]>('/notifications'));
  const prefs = useLoad(() => api<{ plantCare: boolean; weather: boolean; activityReminders: boolean; quietStart: number; quietEnd: number; emailDigest: string; projectTasks: boolean; learning: boolean; orders: boolean; appointments: boolean }>('/notifications/preferences'));
  return (
    <>
      <h1>{tr('Notifications')}</h1>
      <button className="ghost" onClick={async () => { await api('/notifications/read-all', 'POST'); list.reload(); }}>{tr('Mark all read')}</button>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <ul className="list">{list.data!.map((n) => (
        <li key={n.id}><div><strong>{n.readAt ? '' : '● '}{n.title}</strong><small>{n.body}</small></div></li>
      ))}</ul> : <Empty title={tr('All quiet')} />}</State>
      <section><h2>{tr('Preferences')}</h2>
        <State data={prefs.data} error={prefs.error}>{() => (
          <Form submit="Save preferences" reset={false} onSubmit={async (v) => api('/notifications/preferences', 'PUT', { plantCare: v.plantCare === 'on', weather: v.weather === 'on', activityReminders: v.activityReminders === 'on', projectTasks: v.projectTasks === 'on', learning: v.learning === 'on', orders: v.orders === 'on', appointments: v.appointments === 'on', quietStart: Number(v.quietStart), quietEnd: Number(v.quietEnd), emailDigest: v.emailDigest })}>
            <label className="check"><input type="checkbox" name="plantCare" defaultChecked={prefs.data!.plantCare} />{' '}{tr('Plant care')}</label>
            <label className="check"><input type="checkbox" name="weather" defaultChecked={prefs.data!.weather} />{' '}{tr('Weather alerts')}</label>
            <label className="check"><input type="checkbox" name="activityReminders" defaultChecked={prefs.data!.activityReminders} />{' '}{tr('Volunteer activity reminders')}</label>
            {([['projectTasks', 'Project tasks'], ['learning', 'Learning'], ['orders', 'Orders'], ['appointments', 'Appointments']] as const).map(([k, n]) => <label key={k} className="check"><input type="checkbox" name={k} defaultChecked={prefs.data![k]} />{' '}{tr(n)}</label>)}
            <Field label={tr('Email summary (needs a confirmed address)')}><select name="emailDigest" defaultValue={prefs.data!.emailDigest}><option value="NONE">{tr('Off')}</option><option value="DAILY">{tr('Daily')}</option><option value="WEEKLY">{tr('Weekly')}</option></select></Field>
            <div className="grid2"><Field label={tr('Quiet from (hour)')}><input name="quietStart" type="number" min="0" max="23" defaultValue={prefs.data!.quietStart} /></Field>
              <Field label={tr('Quiet until (hour)')}><input name="quietEnd" type="number" min="0" max="23" defaultValue={prefs.data!.quietEnd} /></Field></div>
          </Form>
        )}</State>
      </section>
    </>
  );
}

export function SettingsPage({ onSignOut }: { onSignOut: () => void }) {
  const { data, error, reload } = useLoad(() => api<Profile>('/me'));
  const [theme, setTheme] = useState(localStorage.getItem('gv-theme') ?? 'system');
  const me = useLoad(() => api<{ id: string }>('/me/id'));
  const plan = useLoad(() => api<{ plan: string; aiRequestsPerDay: number }>('/me/plan'));
  return (
    <>
      <h1>{tr('Settings')}</h1>
      <AnalyticsChoice />
      <ThemeChoice />
      <AiSettings />
      <TwoStep />
      <SpaceSection />
      <PublicProfileSettings />
      <Field label={tr('Appearance')}><select value={theme} onChange={(e) => {
        const t = e.target.value; setTheme(t); localStorage.setItem('gv-theme', t); document.documentElement.dataset.theme = t;
      }}><option value="system">{tr('Match device')}</option><option value="light">{tr('Light')}</option><option value="dark">{tr('Dark')}</option></select></Field>
      <State data={data} error={error}>{() => <><p className="muted">{data!.email}</p><ProfileForm profile={data!} submit="Save profile" onSaved={reload} /></>}</State>
      {me.data && <p className="muted">{tr('Account ID:')}{' '}<code>{me.data.id}</code></p>}
      {plan.data && <p className="muted">{tr('Plan:')}{' '}{label(plan.data.plan)} · {plan.data.aiRequestsPerDay}{' '}{tr('AI requests a day.')}</p>}
      <EmailStatus />
      <BillingSection />
      <AccountSection onDeleted={onSignOut} />
      <button className="ghost" onClick={onSignOut}>{tr('Sign out')}</button>
    </>
  );
}
