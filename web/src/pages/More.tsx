import { useState } from 'react';
import { api } from '../api';
import { DueList } from '../DueList';
import type { Due, Profile, Species } from '../types';
import { Empty, Field, Form, State, date, label, text, today, useLoad } from '../ui';
import { AccountSection } from './Account';
import { ProfileForm } from './ProfileForm';

interface Task { id: string; title: string; dueOn: string; completedAt: string | null }

export function TasksPage() {
  const week = useLoad(() => api<Due[]>('/care/due?days=7'));
  const tasks = useLoad(() => api<Task[]>('/tasks'));
  const [range, setRange] = useState(30);
  const end = new Date(Date.now() + range * 86400000).toISOString().slice(0, 10);
  const cal = useLoad(() => api<Due[]>(`/care/calendar?from=${today()}&to=${end}`), [range]);
  return (
    <>
      <h1>Tasks</h1>
      <section><h2>Plant care, next 7 days</h2><State data={week.data} error={week.error}>{() => <DueList items={week.data!} onChange={() => { week.reload(); cal.reload(); }} />}</State></section>
      <section><h2>My tasks</h2>
        <State data={tasks.data} error={tasks.error}>{() => tasks.data!.length ? (
          <ul className="list">{tasks.data!.map((t) => (
            <li key={t.id}><div><strong className={t.completedAt ? 'done' : ''}>{t.title}</strong><small>{date(t.dueOn)}</small></div>
              {!t.completedAt && <button onClick={async () => { await api(`/tasks/${t.id}/complete`, 'POST'); tasks.reload(); }}>Done</button>}</li>
          ))}</ul>
        ) : <Empty title="No tasks" />}</State>
        <Form submit="Add task" onSubmit={async (v) => { await api('/tasks', 'POST', v); tasks.reload(); }}>
          <div className="grid2"><Field label="Task"><input name="title" required /></Field><Field label="Due"><input name="dueOn" type="date" defaultValue={today()} required /></Field></div>
        </Form>
      </section>
      <section><h2>Calendar</h2>
        <div className="actions">{[[7, 'Week'], [30, 'Month'], [90, 'Season'], [365, 'Year']].map(([d, n]) => <button key={n} className={range === d ? '' : 'ghost'} onClick={() => setRange(d as number)}>{n}</button>)}</div>
        <p className="muted">Dates after the next one are estimates and move with what you record.</p>
        <State data={cal.data} error={cal.error}>{() => <ul className="list">{cal.data!.slice(0, 200).map((d, i) => <li key={i}><strong>{date(d.dueOn)}</strong><small>{label(d.careType)} {d.plantName} · {d.gardenName}</small></li>)}</ul>}</State>
      </section>
    </>
  );
}

export function SpeciesPage() {
  const [q, setQ] = useState('');
  const { data, error } = useLoad(() => api<Species[]>(`/species?q=${encodeURIComponent(q)}`), [q]);
  return (
    <>
      <h1>Explore plants</h1>
      <p className="muted">Starter catalogue. Entries are not yet expert reviewed.</p>
      <input type="search" aria-label="Search plants" placeholder="Search by common, scientific or regional name" value={q} onChange={(e) => setQ(e.target.value)} />
      <State data={data} error={error}>{() => data!.length ? (
        <div className="cards">{data!.map((s) => (
          <article key={s.id} className="card">
            <h3>{s.commonName}</h3><p><i>{s.scientificName}</i> · {s.family}</p>
            <p>{s.description}</p>
            <small>{label(s.sunlight)} sun · water about every {s.waterIntervalDays} days · {label(s.difficulty)}<br />Native range: {s.nativeRange}
              {s.regionalNames && <><br />Also: {s.regionalNames}</>}</small>
            {(s.toxicToPets || s.toxicToHumans) && <small className="advice">Toxic: {s.toxicityNote}</small>}
          </article>
        ))}</div>
      ) : <Empty title="No matches" />}</State>
    </>
  );
}

interface Entry { id: string; entryDate: string; title: string; body: string; tags: string }

export function JournalPage() {
  const [q, setQ] = useState('');
  const { data, error, reload } = useLoad(() => api<Entry[]>(`/journal?q=${encodeURIComponent(q)}`), [q]);
  return (
    <>
      <h1>Nature journal</h1>
      <Form submit="Save entry" onSubmit={async (v) => { await api('/journal', 'POST', { entryDate: v.entryDate, title: v.title, body: v.body, tags: text(v.tags) }); reload(); }}>
        <div className="grid2"><Field label="Title"><input name="title" required /></Field><Field label="Date"><input name="entryDate" type="date" defaultValue={today()} required /></Field></div>
        <Field label="What did you notice?"><textarea name="body" required /></Field>
        <Field label="Tags"><input name="tags" /></Field>
      </Form>
      <input type="search" aria-label="Search journal" placeholder="Search entries" value={q} onChange={(e) => setQ(e.target.value)} />
      <State data={data} error={error}>{() => data!.length ? <ul className="list">{data!.map((e) => (
        <li key={e.id}><div><strong>{e.title}</strong><small>{date(e.entryDate)} {e.tags}</small><p>{e.body}</p></div>
          <button className="ghost" onClick={async () => { if (confirm('Delete this entry?')) { await api(`/journal/${e.id}`, 'DELETE'); reload(); } }}>Delete</button></li>
      ))}</ul> : <Empty title="No entries yet" />}</State>
    </>
  );
}

export function NotificationsPage() {
  const list = useLoad(() => api<{ id: string; title: string; body: string; readAt: string | null; createdAt: string }[]>('/notifications'));
  const prefs = useLoad(() => api<{ plantCare: boolean; weather: boolean; activityReminders: boolean; quietStart: number; quietEnd: number }>('/notifications/preferences'));
  return (
    <>
      <h1>Notifications</h1>
      <button className="ghost" onClick={async () => { await api('/notifications/read-all', 'POST'); list.reload(); }}>Mark all read</button>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <ul className="list">{list.data!.map((n) => (
        <li key={n.id}><div><strong>{n.readAt ? '' : '● '}{n.title}</strong><small>{n.body}</small></div></li>
      ))}</ul> : <Empty title="All quiet" />}</State>
      <section><h2>Preferences</h2>
        <State data={prefs.data} error={prefs.error}>{() => (
          <Form submit="Save preferences" reset={false} onSubmit={async (v) => api('/notifications/preferences', 'PUT', { plantCare: v.plantCare === 'on', weather: v.weather === 'on', activityReminders: v.activityReminders === 'on', quietStart: Number(v.quietStart), quietEnd: Number(v.quietEnd) })}>
            <label className="check"><input type="checkbox" name="plantCare" defaultChecked={prefs.data!.plantCare} /> Plant care</label>
            <label className="check"><input type="checkbox" name="weather" defaultChecked={prefs.data!.weather} /> Weather alerts</label>
            <label className="check"><input type="checkbox" name="activityReminders" defaultChecked={prefs.data!.activityReminders} /> Volunteer activity reminders</label>
            <div className="grid2"><Field label="Quiet from (hour)"><input name="quietStart" type="number" min="0" max="23" defaultValue={prefs.data!.quietStart} /></Field>
              <Field label="Quiet until (hour)"><input name="quietEnd" type="number" min="0" max="23" defaultValue={prefs.data!.quietEnd} /></Field></div>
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
  return (
    <>
      <h1>Settings</h1>
      <Field label="Appearance"><select value={theme} onChange={(e) => {
        const t = e.target.value; setTheme(t); localStorage.setItem('gv-theme', t); document.documentElement.dataset.theme = t;
      }}><option value="system">Match device</option><option value="light">Light</option><option value="dark">Dark</option></select></Field>
      <State data={data} error={error}>{() => <><p className="muted">{data!.email}</p><ProfileForm profile={data!} submit="Save profile" onSaved={reload} /></>}</State>
      {me.data && <p className="muted">Account ID: <code>{me.data.id}</code></p>}
      <AccountSection onDeleted={onSignOut} />
      <button className="ghost" onClick={onSignOut}>Sign out</button>
    </>
  );
}
