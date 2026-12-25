import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { inr } from '../money';
import { t } from '../i18n';
import { prepareImage } from '../image';
import { AuthImage } from './Knowledge';
import { save } from './Open';

const fail = (e: Error) => alert(e.message);

export function Picture({ kind, id, canEdit }: { kind: 'group' | 'listing' | 'business' | 'tree' | 'ticket'; id: string; canEdit: boolean }) {
  const path = `/attachments/${kind}/${id}`;
  const [version, setVersion] = useState(0);
  return (
    <>
      <AuthImage key={version} path={path} alt={t('Photo')} />
      {canEdit && <details><summary>{t('Add or change photo')}</summary>
        <input type="file" accept="image/*" aria-label={t('Photo')} onChange={async (e) => {
          const file = e.target.files?.[0];
          if (file) await api(path, 'POST', await prepareImage(file)).then(() => setVersion(version + 1)).catch(fail);
        }} />
        <button className="link" onClick={() => api(path, 'DELETE').then(() => setVersion(version + 1)).catch(fail)}>{t('Remove photo')}</button>
      </details>}
    </>
  );
}

export function PublicProfileSettings() {
  const p = useLoad(() => api<{ visible: boolean; bio: string | null }>('/me/public-profile'), []);
  const me = useLoad(() => api<{ id: string }>('/me/id'), []).data?.id;
  if (!p.data) return null;
  return (
    <details><summary>{t('Public profile')}</summary>
      <p className="muted">{t('Off by default. When on, signed-in people can see your name, this text, your shared sighting count and volunteer hours.')}</p>
      <Form submit={t('Save')} reset={false} onSubmit={async (v) => { await api('/me/public-profile', 'PUT', { visible: v.visible === 'on', bio: text(v.bio) }); p.reload(); }}>
        <label className="check"><input type="checkbox" name="visible" defaultChecked={p.data.visible} /> {t('Show my profile')}</label>
        <Field label={t('About you')}><textarea name="bio" maxLength={500} defaultValue={p.data.bio ?? ''} /></Field>
      </Form>
      {me && <Link to={`/people/${me}`}>{t('See my profile')}</Link>}
    </details>
  );
}

export function ProfilePage() {
  const { id = '' } = useParams();
  const p = useLoad(() => api<{ displayName: string; bio: string | null; expertField: string | null; observations: number; volunteerHours: number }>(`/users/${id}/profile`), [id]);
  return (
    <State data={p.data} error={p.error}>{() => <section>
      <h1>{p.data!.displayName}</h1>
      {p.data!.expertField && <p>{t('Verified expert')}: {p.data!.expertField}</p>}
      {p.data!.bio && <p className="pre">{p.data!.bio}</p>}
      <p>{t('Shared sightings')}: {p.data!.observations} · {t('Volunteer hours')}: {p.data!.volunteerHours}</p>
    </section>}</State>
  );
}

interface Challenge { id: string; title: string; metric: string; target: number; startsOn: string; endsOn: string; members: number; joined: boolean; total: number; mine: number }

export function GroupChallenges({ groupId, moderator }: { groupId: string; moderator: boolean }) {
  const base = `/groups/${groupId}/challenges`;
  const list = useLoad(() => api<Challenge[]>(base), [groupId]);
  return (
    <section><h2>{t('Group challenges')}</h2>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <ul className="list">{list.data!.map((c) => <li key={c.id}>
        <div><strong>{c.title}</strong><small>{label(c.metric)} · {c.total}/{c.target} · {t('Joined')}: {c.members} · {date(c.startsOn)} – {date(c.endsOn)}{c.joined ? ` · ${t('Yours')}: ${c.mine}` : ''}</small>
          <progress max={c.target} value={Math.min(c.total, c.target)} /></div>
        <button className="ghost" onClick={() => api(`${base}/${c.id}/membership`, c.joined ? 'DELETE' : 'PUT').then(list.reload).catch(fail)}>{c.joined ? t('Leave') : t('Join')}</button>
      </li>)}</ul> : <Empty title={t('No group challenges yet')} />}</State>
      {moderator && <details><summary>{t('New group challenge')}</summary>
        <Form submit={t('Create')} onSubmit={async (v) => { await api(base, 'POST', { title: v.title, metric: v.metric, target: num(v.target), startsOn: v.startsOn, endsOn: v.endsOn }); list.reload(); }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} /></Field>
          <Field label={t('What is counted')}><select name="metric"><Options values={['CARE', 'JOURNAL', 'OBSERVATION']} /></select></Field>
          <Field label={t('Team target')}><input name="target" type="number" min="1" required /></Field>
          <Field label={t('Starts')}><input name="startsOn" type="date" defaultValue={today()} required /></Field>
          <Field label={t('Ends')}><input name="endsOn" type="date" min={today()} required /></Field>
        </Form></details>}
    </section>
  );
}

export function Matches() {
  const list = useLoad(() => api<{ activityId: string; projectId: string; project: string; activity: string; startsAt: string; locality: string | null; score: number }[]>('/volunteering/matches'), []);
  if (!list.data?.length) return null;
  return (
    <section><h2>{t('Open opportunities for you')}</h2>
      <ul className="list">{list.data.map((m) => <li key={m.activityId}><div><Link to={`/projects/${m.projectId}`}>{m.activity}</Link>
        <small>{m.project} · {date(m.startsAt)}{m.locality ? ` · ${m.locality}` : ''}{m.score > 0 ? ` · ${t('Matches your profile')}` : ''}</small></div></li>)}</ul>
    </section>
  );
}

export const OrgReport = ({ orgId }: { orgId: string }) => (
  <button className="ghost" onClick={() => save(`/organizations/${orgId}/report.csv`, 'organisation-report.csv').catch(fail)}>{t('Download report (CSV)')}</button>
);

interface Summary { orderId: string; businessName: string; buyer: string | null; status: string; paymentStatus: string; totalMinor: number; deliveryFeeMinor: number; currency: string; createdAt: string; items: { title: string; unitPriceMinor: number; quantity: number }[] }

export function OrderSummaryPage() {
  const { id = '' } = useParams();
  const s = useLoad(() => api<Summary>(`/market/orders/${id}/summary`), [id]);
  return (
    <State data={s.data} error={s.error}>{() => { const d = s.data!; return <section>
      <h1>{t('Order summary')}</h1>
      <p>{d.businessName} → {d.buyer}<br />{date(d.createdAt)} · {d.orderId}<br />{label(d.status)} · {label(d.paymentStatus)}</p>
      <table><tbody>
        {d.items.map((i) => <tr key={i.title}><td>{i.title}</td><td>{i.quantity} × {inr(i.unitPriceMinor, d.currency)}</td><td>{inr(i.quantity * i.unitPriceMinor, d.currency)}</td></tr>)}
        {d.deliveryFeeMinor > 0 && <tr><td colSpan={2}>{t('Delivery')}</td><td>{inr(d.deliveryFeeMinor, d.currency)}</td></tr>}
        <tr><th colSpan={2}>{t('Total')}</th><th>{inr(d.totalMinor, d.currency)}</th></tr>
      </tbody></table>
      <p className="muted">{t('This is a record of the order, not a tax invoice.')}</p>
      <button onClick={() => window.print()}>{t('Print')}</button>
    </section>; }}</State>
  );
}

export function QuoteMessages({ quoteId }: { quoteId: string }) {
  const [open, setOpen] = useState(false);
  const [list, setList] = useState<{ id: string; mine: boolean; body: string }[]>([]);
  const load = () => api<typeof list>(`/market/quotes/${quoteId}/messages`).then(setList).catch(fail);
  useEffect(() => { if (open) load(); }, [open]); // eslint-disable-line
  return (
    <details onToggle={(e) => setOpen(e.currentTarget.open)}><summary>{t('Messages')}</summary>
      <ul>{list.map((m) => <li key={m.id}><strong>{m.mine ? t('You') : t('Them')}:</strong> {m.body}</li>)}</ul>
      <Form submit={t('Send')} onSubmit={async (v) => { await api(`/market/quotes/${quoteId}/messages`, 'POST', v); await load(); }}>
        <Field label={t('Message')}><input name="body" required maxLength={1000} /></Field>
      </Form>
    </details>
  );
}

export function CourseEditor({ course, lessons, done }: { course: { id: string; title: string; level: string; summary: string }; lessons: { id: string; title: string; body: string; videoUrl: string | null }[]; done: () => void }) {
  const base = `/academy/courses/${course.id}`;
  return (
    <details><summary>{t('Edit course')}</summary>
      <Form submit={t('Save')} reset={false} onSubmit={async (v) => { await api(base, 'PUT', v); done(); }}>
        <Field label={t('Title')}><input name="title" required maxLength={120} defaultValue={course.title} /></Field>
        <Field label={t('Level')}><select name="level" defaultValue={course.level}><Options values={['BEGINNER', 'INTERMEDIATE', 'ADVANCED']} /></select></Field>
        <Field label={t('Summary')}><textarea name="summary" required maxLength={500} defaultValue={course.summary} /></Field>
      </Form>
      {lessons.map((l) => <details key={l.id}><summary>{l.title}</summary>
        <Form submit={t('Save')} reset={false} onSubmit={async (v) => { await api(`${base}/lessons/${l.id}`, 'PUT', { title: v.title, body: v.body, videoUrl: text(v.videoUrl) }); done(); }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} defaultValue={l.title} /></Field>
          <Field label={t('Text')}><textarea name="body" required maxLength={8000} defaultValue={l.body} /></Field>
          <Field label={t('Video link')}><input name="videoUrl" type="url" defaultValue={l.videoUrl ?? ''} /></Field>
        </Form></details>)}
    </details>
  );
}
