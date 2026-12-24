import { useState } from 'react';
import { api } from '../api';
import { Empty, Field, Form, State, date, label, text, useLoad } from '../ui';

interface Activity { id: string; title: string; startsAt: string; meetingPoint: string | null; safetyNotes: string | null; capacity: number; registered: number; myStatus: string | null }
interface Volunteer { userId: string; displayName: string; status: string; attended: boolean; hours: number | null }
interface Participation { activityId: string; project: string; activity: string; startsAt: string; name: string; hours: number }

function Attendance({ activityId, started }: { activityId: string; started: boolean }) {
  const list = useLoad(() => api<Volunteer[]>(`/activities/${activityId}/volunteers`), [activityId]);
  return (
    <State data={list.data} error={list.error}>{() => list.data!.length ? (
      <ul className="list">{list.data!.map((v) => (
        <li key={v.userId}>
          <span>{v.displayName} <span className="muted">{label(v.status)}{v.attended ? ` · attended, ${v.hours} h` : ''}</span></span>
          {started && v.status === 'REGISTERED' && <Form submit="Record hours" onSubmit={async (x) => { await api(`/activities/${activityId}/attendance/${v.userId}`, 'PUT', { hours: Number(x.hours) }); list.reload(); }}>
            <Field label="Hours"><input name="hours" type="number" min={0.25} max={24} step={0.25} required /></Field>
          </Form>}
        </li>
      ))}</ul>
    ) : <p className="muted">No signups yet.</p>}</State>
  );
}

export function Activities({ projectId, manage }: { projectId: string; manage: boolean }) {
  const { data, error, reload } = useLoad(() => api<Activity[]>(`/projects/${projectId}/activities`), [projectId]);
  const [open, setOpen] = useState('');
  const act = (id: string, method: string) => api(`/activities/${id}/signup`, method).then(reload).catch((e: Error) => alert(e.message));
  return (
    <section>
      <h2>Volunteer activities</h2>
      <State data={data} error={error}>{() => data!.length ? <>{data!.map((a) => {
        const started = new Date(a.startsAt) <= new Date();
        return (
          <article key={a.id} className="card">
            <h3>{a.title}</h3>
            <small>{new Date(a.startsAt).toLocaleString()} · {a.registered}/{a.capacity} places taken{a.meetingPoint ? ` · meet: ${a.meetingPoint}` : ''}</small>
            {a.safetyNotes && <p className="advice">{a.safetyNotes}</p>}
            <div className="actions">
              {a.myStatus && <span>You are {a.myStatus === 'WAITLISTED' ? 'on the waitlist' : 'signed up'}.</span>}
              {!a.myStatus && !started && <button onClick={() => act(a.id, 'PUT')}>{a.registered < a.capacity ? 'Sign up' : 'Join the waitlist'}</button>}
              {a.myStatus && !started && <button className="ghost" onClick={() => act(a.id, 'DELETE')}>Cancel my place</button>}
              {manage && <button className="link" aria-expanded={open === a.id} onClick={() => setOpen(open === a.id ? '' : a.id)}>Volunteers</button>}
            </div>
            {open === a.id && <Attendance activityId={a.id} started={started} />}
          </article>
        );
      })}</> : <p className="muted">No activities planned.</p>}</State>
      {manage && <Form submit="Add activity" onSubmit={async (v) => {
        await api(`/projects/${projectId}/activities`, 'POST', { title: v.title, startsAt: new Date(v.startsAt).toISOString(), meetingPoint: text(v.meetingPoint), safetyNotes: text(v.safetyNotes), capacity: Number(v.capacity) });
        reload();
      }}>
        <div className="grid2">
          <Field label="Title"><input name="title" required maxLength={120} /></Field>
          <Field label="Starts"><input name="startsAt" type="datetime-local" required /></Field>
          <Field label="Places"><input name="capacity" type="number" min={1} max={5000} required /></Field>
          <Field label="Meeting point"><input name="meetingPoint" maxLength={200} /></Field>
        </div>
        <Field label="Safety notes"><textarea name="safetyNotes" maxLength={1000} /></Field>
      </Form>}
    </section>
  );
}

export function VolunteeringPage() {
  const { data, error } = useLoad(() => api<Participation[]>('/volunteering'), []);
  const total = data?.reduce((a, p) => a + p.hours, 0) ?? 0;
  return (
    <>
      <h1>My volunteering</h1>
      <State data={data} error={error}>{() => data!.length ? (
        <article className="card">
          <h3>Participation record</h3>
          <p>{data![0].name} · {total} hours, as recorded by project managers.</p>
          <table><thead><tr><th>Date</th><th>Project</th><th>Activity</th><th>Hours</th></tr></thead>
            <tbody>{data!.map((p) => <tr key={p.activityId}><td>{date(p.startsAt)}</td><td>{p.project}</td><td>{p.activity}</td><td>{p.hours}</td></tr>)}</tbody></table>
          <button onClick={() => window.print()}>Print</button>
        </article>
      ) : <Empty title="No attended activities yet">Sign up from a project page. Hours appear once a manager records your attendance.</Empty>}</State>
    </>
  );
}
