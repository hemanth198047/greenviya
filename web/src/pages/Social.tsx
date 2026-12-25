import { CommissionStatements, Retention, SearchIndex } from './Security';
import { useState } from 'react';
import { api } from '../api';
import { prepareImage } from '../image';
import { Empty, Field, Form, Options, State, date, label, text, useLoad } from '../ui';
import { t } from '../i18n';
import { AuthImage } from './Knowledge';

const fail = (e: Error) => alert(e.message);

interface Contact { userId: string; displayName: string; expertField: string | null; unread: number }

export function MessagesPage() {
  const people = useLoad(() => api<Contact[]>('/messages'), []);
  const [who, setWho] = useState<Contact>();
  return (
    <>
      <h1>{t('Messages')}</h1>
      <p className="muted">{t('You can write to people who share a group with you. Block someone from their post to stop messages.')}</p>
      <State data={people.data} error={people.error}>{() => people.data!.length ? <div className="actions">
        {people.data!.map((p) => <button key={p.userId} className={who?.userId === p.userId ? '' : 'ghost'} onClick={() => setWho(p)}>{p.displayName}{p.expertField ? ` ✓ ${p.expertField}` : ''}{p.unread ? ` (${p.unread})` : ''}</button>)}
      </div> : <Empty title={t('No one to message yet')}>{t('Join a group first.')}</Empty>}</State>
      {who && <Thread key={who.userId} who={who} />}
    </>
  );
}

function Thread({ who }: { who: Contact }) {
  const list = useLoad(() => api<{ id: string; mine: boolean; body: string; createdAt: string }[]>(`/messages/${who.userId}`), [who.userId]);
  return (
    <section><h2>{who.displayName}</h2>
      <State data={list.data} error={list.error}>{() => <ul className="list">{list.data!.map((m) => <li key={m.id}><div><small>{m.mine ? t('You') : who.displayName} · {date(m.createdAt)}</small><p className="pre">{m.body}</p></div>
        {!m.mine && <button className="link" onClick={() => api(`/messages/report/${m.id}`, 'POST').then(() => alert(t('Report recorded.'))).catch(fail)}>{t('Report')}</button>}</li>)}</ul>}</State>
      <button type="button" className="link" onClick={list.reload}>{t('Refresh')}</button>
      <Form submit={t('Send')} onSubmit={async (v) => { await api(`/messages/${who.userId}`, 'POST', v); list.reload(); }}>
        <Field label={t('Message')}><textarea name="body" required maxLength={2000} /></Field>
      </Form>
    </section>
  );
}

/** A single photo on a post or proposal, with an upload control for whoever may add it. */
export function Attachment({ path, canAdd }: { path: string; canAdd: boolean }) {
  const [version, setVersion] = useState(0);
  return (
    <>
      <AuthImage key={version} path={path} alt={t('Photo')} />
      {canAdd && <details><summary>{t('Add a photo')}</summary><input type="file" accept="image/*" onChange={async (e) => {
        const file = e.target.files?.[0];
        if (file) await api(path, 'POST', await prepareImage(file)).then(() => setVersion(version + 1)).catch(fail);
      }} /></details>}
    </>
  );
}

export function Exchanges({ postId }: { postId: string }) {
  const list = useLoad(() => api<{ id: string; requester: string; message: string; status: string; ownPost: boolean; mine: boolean }[]>(`/posts/${postId}/exchanges`), [postId]);
  const mine = list.data?.some((x) => x.mine);
  const answer = (id: string, status: string) => api(`/exchanges/${id}`, 'PUT', { status }).then(list.reload).catch(fail);
  return (
    <details><summary>{t('Exchange requests')}</summary>
      <ul className="list">{list.data?.map((x) => <li key={x.id}><div><strong>{x.requester}</strong><small>{x.message} · {label(x.status)}</small></div>
        {!x.mine && x.status === 'REQUESTED' && <span className="actions"><button className="ghost" onClick={() => answer(x.id, 'ACCEPTED')}>{t('Accept')}</button><button className="link" onClick={() => answer(x.id, 'DECLINED')}>{t('Decline')}</button></span>}
        {!x.mine && x.status === 'ACCEPTED' && <button className="ghost" onClick={() => answer(x.id, 'COMPLETED')}>{t('Handed over')}</button>}</li>)}</ul>
      {!mine && !list.data?.some((x) => x.ownPost) && <Form submit={t('Ask for this')} onSubmit={async (v) => { await api(`/posts/${postId}/exchanges`, 'POST', v); list.reload(); }}>
        <Field label={t('Message')}><input name="body" required maxLength={2000} /></Field>
      </Form>}
    </details>
  );
}

export function GardenGoals({ gardenId, canEdit }: { gardenId: string; canEdit: boolean }) {
  const base = `/gardens/${gardenId}/goals`;
  const list = useLoad(() => api<{ id: string; title: string; target: number; progress: number; dueOn: string | null }[]>(base), [gardenId]);
  return (
    <section><h2>{t('Shared goals')}</h2>
      <ul className="list">{list.data?.map((g) => <li key={g.id}><div><strong>{g.title}</strong><small>{g.progress}/{g.target}{g.dueOn ? ` · ${date(g.dueOn)}` : ''}</small></div>
        {canEdit && g.progress < g.target && <button className="ghost" onClick={() => api(`${base}/${g.id}/progress`, 'POST', { by: 1 }).then(list.reload).catch(fail)}>+1</button>}</li>)}</ul>
      {canEdit && <Form submit={t('Add goal')} onSubmit={async (v) => { await api(base, 'POST', { title: v.title, target: Number(v.target), dueOn: v.dueOn || null }); list.reload(); }}>
        <div className="grid2">
          <Field label={t('Goal')}><input name="title" required maxLength={150} /></Field>
          <Field label={t('How many')}><input name="target" type="number" min="1" defaultValue={10} required /></Field>
          <Field label={t('Due')}><input name="dueOn" type="date" /></Field>
        </div>
      </Form>}
    </section>
  );
}

const rupees = (minor: number) => `₹${(minor / 100).toFixed(2)}`;

export function SellerTools({ businessId }: { businessId: string }) {
  const base = `/market/businesses/${businessId}`;
  const f = useLoad(() => api<{ orders: number; completed: number; revenueMinor: number; commissionMinor: number; top: { title: string; quantity: number; totalMinor: number }[] }>(`${base}/figures`), [businessId]);
  return (
    <>
      <details><summary>{t('Figures')}</summary>
        {f.data && <><p>{t('Orders')}: {f.data.orders} · {t('Completed')}: {f.data.completed} · {t('Revenue')}: {rupees(f.data.revenueMinor)} · {t('Commission')}: {rupees(f.data.commissionMinor)}</p>
          <ul className="list">{f.data.top.map((x) => <li key={x.title}><small>{x.title} · {x.quantity} · {rupees(x.totalMinor)}</small></li>)}</ul></>}
      </details>
      <details><summary>{t('Location and qualification')}</summary>
        <Form submit={t('Save')} onSubmit={async (v) => {
          let at: GeolocationCoordinates | undefined;
          if (v.locate === 'on') at = await new Promise<GeolocationCoordinates>((ok, no) => navigator.geolocation.getCurrentPosition((p) => ok(p.coords), () => no(new Error('Location was not shared'))));
          await api(`${base}/profile`, 'PUT', { latitude: at?.latitude ?? null, longitude: at?.longitude ?? null, qualification: text(v.qualification) });
        }}>
          <Field label={t('Qualification or licence, if any')}><input name="qualification" maxLength={300} /></Field>
          <label className="check"><input type="checkbox" name="locate" /> {t('I am at the business now: use this location')}</label>
        </Form>
      </details>
      <CommissionStatements path={`${base}/commission`} payable />
      <Slots businessId={businessId} owner />
    </>
  );
}

export function Slots({ businessId, owner }: { businessId: string; owner?: boolean }) {
  const list = useLoad(() => api<{ id: string; startsAt: string; minutes: number; taken: boolean; mine: boolean; bookedBy: string | null; note: string | null }[]>(`/market/businesses/${businessId}/slots`), [businessId]);
  return (
    <details><summary>{t('Appointments')}</summary>
      <ul className="list">{list.data?.map((s) => <li key={s.id}><div><strong>{new Date(s.startsAt).toLocaleString()}</strong><small>{s.minutes} min{s.bookedBy ? ` · ${s.bookedBy}` : ''}{s.note ? ` · ${s.note}` : ''}</small></div>
        {!owner && !s.taken && <button className="ghost" onClick={() => api(`/market/slots/${s.id}/booking`, 'POST', { note: prompt(t('Note for the provider')) }).then(list.reload).catch(fail)}>{t('Book')}</button>}
        {s.mine && <button className="link" onClick={() => api(`/market/slots/${s.id}/booking`, 'DELETE').then(list.reload).catch(fail)}>{t('Cancel booking')}</button>}
        {s.taken && !s.mine && <small>{t('Booked')}</small>}</li>)}</ul>
      {owner && <Form submit={t('Offer a time')} onSubmit={async (v) => { await api(`/market/businesses/${businessId}/slots`, 'POST', { startsAt: new Date(v.startsAt).toISOString(), minutes: Number(v.minutes) }); list.reload(); }}>
        <div className="grid2"><Field label={t('Starts')}><input name="startsAt" type="datetime-local" required /></Field><Field label={t('Minutes')}><input name="minutes" type="number" min="15" max="480" defaultValue={60} required /></Field></div>
      </Form>}
    </details>
  );
}

export function Qualification({ businessId }: { businessId: string }) {
  const p = useLoad(() => api<{ qualification: string | null; verified: boolean }>(`/market/businesses/${businessId}/profile`), [businessId]);
  if (!p.data?.qualification) return null;
  return <p className="muted">{p.data.qualification} · {p.data.verified ? t('Checked by Greenviya') : t('Not checked')}</p>;
}

export function NearbySellers() {
  const [list, setList] = useState<{ id: string; name: string; locality: string | null; distanceKm: number }[]>();
  return (
    <>
      <button type="button" className="ghost" onClick={() => navigator.geolocation.getCurrentPosition((p) => api<NonNullable<typeof list>>(`/market/nearby?lat=${p.coords.latitude.toFixed(2)}&lon=${p.coords.longitude.toFixed(2)}`).then(setList).catch(fail), () => alert('Location was not shared'))}>{t('Nurseries and services near me')}</button>
      {list && <ul className="list">{list.map((b) => <li key={b.id}><a href={`/market/${b.id}`}>{b.name}</a><small>{b.locality} · {b.distanceKm.toFixed(1)} km</small></li>)}{!list.length && <li className="muted">{t('None found nearby.')}</li>}</ul>}
    </>
  );
}

export function Operations() {
  const system = useLoad(() => api<Record<string, string | number>>('/admin/system'), []);
  const ai = useLoad(() => api<{ feature: string; calls: number; failed: number; inputTokens: number; outputTokens: number }[]>('/admin/ai-usage'), []);
  const subs = useLoad(() => api<{ plan: string; accounts: number }[]>('/admin/subscriptions'), []);
  const adoption = useLoad(() => api<Record<string, number>>('/admin/adoption'), []);
  const quals = useLoad(() => api<{ id: string; name: string; qualification: string }[]>('/admin/qualifications'), []);
  const restricted = useLoad(() => api<{ term: string; reason: string }[]>('/admin/restricted-species'), []);
  const rows = (o?: Record<string, string | number>) => <ul className="list">{Object.entries(o ?? {}).map(([k, v]) => <li key={k}><small>{k}: {v}</small></li>)}</ul>;
  return (
    <section><h2>{t('Operations')}</h2>
      <details><summary>{t('System and settings')}</summary>{rows(system.data)}</details>
      <details><summary>{t('AI use, last 30 days')}</summary><ul className="list">{ai.data?.map((a) => <li key={a.feature}><small>{label(a.feature)}: {a.calls} ({a.failed} failed) · {a.inputTokens} / {a.outputTokens} tokens</small></li>)}</ul></details>
      <details><summary>{t('Subscriptions and adoption')}</summary><ul className="list">{subs.data?.map((s) => <li key={s.plan}><small>{label(s.plan)}: {s.accounts}</small></li>)}</ul>{rows(adoption.data)}</details>
      <details><summary>{t('Seller qualifications to check')}</summary><ul className="list">{quals.data?.map((q) => <li key={q.id}><small>{q.name}: {q.qualification}</small>
        <button className="ghost" onClick={() => api(`/admin/qualifications/${q.id}`, 'PUT', { verified: true }).then(quals.reload).catch(fail)}>{t('Mark checked')}</button></li>)}</ul></details>
      <details><summary>{t('Restricted and invasive species')}</summary><ul className="list">{restricted.data?.map((r) => <li key={r.term}><small>{r.term}: {r.reason}</small></li>)}</ul>
        <Form submit={t('Add restriction')} onSubmit={async (v) => { await api('/admin/restricted-species', 'POST', v); restricted.reload(); }}>
          <div className="grid2"><Field label={t('Name')}><input name="term" required maxLength={80} /></Field><Field label={t('Reason')}><input name="reason" required maxLength={300} /></Field></div>
        </Form></details>
      <CommissionStatements path="/admin/commission" admin />
      <Retention />
      <SearchIndex />
      <details><summary>{t('Send an announcement')}</summary>
        <Form submit={t('Send to everyone')} onSubmit={async (v) => { if (confirm(t('Send this to every account?'))) await api('/admin/announcements', 'POST', v); }}>
          <Field label={t('Title')}><input name="title" required maxLength={100} /></Field>
          <Field label={t('Message')}><textarea name="body" required maxLength={500} /></Field>
        </Form></details>
    </section>
  );
}

export const PLANS = ['FREE', 'PLUS', 'FAMILY', 'PROFESSIONAL', 'COMMUNITY', 'ENTERPRISE'];
export function PlanOptions() { return <Options values={PLANS} />; }

export function AnalyticsChoice() {
  const c = useLoad(() => api<{ granted: boolean }>('/me/analytics-consent'), []);
  return (
    <label className="check"><input type="checkbox" checked={c.data?.granted ?? false} onChange={(e) => api('/me/analytics-consent', 'PUT', { granted: e.target.checked }).then(c.reload).catch(fail)} /> {t('Count my activity in anonymous adoption figures')}</label>
  );
}
