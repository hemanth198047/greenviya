import { useState } from 'react';
import { api } from '../api';
import { inr } from '../money';
import { Articles, Catalogue, Flags, NewChallenge, SupportQueue } from './AdminContent';
import { Empty, Field, Form, State, date, label, text, useLoad } from '../ui';

const act = (p: Promise<unknown>, then: () => void) => p.then(then).catch((e: Error) => alert(e.message));

function Plans() {
  const [done, setDone] = useState('');
  return (
    <section>
      <h2>Account plan</h2>
      <Form submit="Set plan" onSubmit={async (v) => { await api(`/admin/users/${v.id.trim()}/plan`, 'PUT', { plan: v.plan }); setDone('Plan updated.'); }}>
        <div className="grid2"><Field label="Account ID"><input name="id" required /></Field>
          <Field label="Plan"><select name="plan"><option value="FREE">Free</option><option value="PLUS">Plus</option></select></Field></div>
      </Form>
      {done && <p role="status">{done}</p>}
    </section>
  );
}

function Approvals() {
  const [status, setStatus] = useState('PENDING');
  const list = useLoad(() => api<{ id: string; kind: string; name: string; description: string; locality: string | null; owner: string }[]>(`/admin/businesses?status=${status}`), [status]);
  const decide = (id: string, next: string) => {
    const note = next === 'APPROVED' ? null : prompt('Note for the owner (optional)');
    act(api(`/admin/businesses/${id}`, 'PUT', { status: next, note: text(note ?? '') }), list.reload);
  };
  return (
    <section>
      <h2>Businesses</h2>
      <Field label="Show"><select value={status} onChange={(e) => setStatus(e.target.value)}>{['PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED'].map((s) => <option key={s} value={s}>{label(s)}</option>)}</select></Field>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <>{list.data!.map((b) => (
        <article key={b.id} className="card">
          <h3>{b.name}</h3><small>{label(b.kind)} · {b.locality} · {b.owner}</small><p>{b.description}</p>
          <div className="actions">
            {status !== 'APPROVED' && <button onClick={() => decide(b.id, 'APPROVED')}>Approve</button>}
            {status === 'PENDING' && <button className="ghost" onClick={() => decide(b.id, 'REJECTED')}>Reject</button>}
            {status === 'APPROVED' && <button className="ghost" onClick={() => decide(b.id, 'SUSPENDED')}>Suspend</button>}
          </div>
        </article>
      ))}</> : <p className="muted">None.</p>}</State>
    </section>
  );
}

function Reports() {
  const list = useLoad(() => api<{ targetType: string; targetId: string; content: string | null; reports: number; reasons: string }[]>('/admin/reports'), []);
  const resolve = (targetType: string, targetId: string, hide: boolean) => act(api('/admin/reports/resolve', 'POST', { targetType, targetId, hide }), list.reload);
  return (
    <section>
      <h2>Reported content</h2>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <>{list.data!.map((r) => (
        <article key={r.targetType + r.targetId} className="card">
          <small>{label(r.targetType)} · {r.reports} report(s): {r.reasons}</small>
          <p>{r.content ?? 'This content no longer exists.'}</p>
          <div className="actions"><button onClick={() => resolve(r.targetType, r.targetId, true)}>Hide</button><button className="ghost" onClick={() => resolve(r.targetType, r.targetId, false)}>Keep visible</button></div>
        </article>
      ))}</> : <p className="muted">Nothing to review.</p>}</State>
    </section>
  );
}

function Users() {
  const [q, setQ] = useState('');
  const list = useLoad(() => (q ? api<{ id: string; email: string; displayName: string; suspended: boolean }[]>(`/admin/users?q=${encodeURIComponent(q)}`) : Promise.resolve([])), [q]);
  return (
    <section>
      <h2>Accounts</h2>
      <Form submit="Search" reset={false} onSubmit={async (v) => setQ(v.q)}><Field label="Name or email"><input name="q" required minLength={3} /></Field></Form>
      <State data={list.data} error={list.error}>{() => <ul className="list">{list.data!.map((u) => (
        <li key={u.id}><span>{u.displayName} <span className="muted">{u.email}{u.suspended ? ' · suspended' : ''}</span></span>
          <button className="link" onClick={() => { if (confirm(`${u.suspended ? 'Restore' : 'Suspend'} ${u.email}?`)) act(api(`/admin/users/${u.id}`, 'PUT', { suspended: !u.suspended }), list.reload); }}>{u.suspended ? 'Restore' : 'Suspend'}</button></li>
      ))}</ul>}</State>
    </section>
  );
}

function Refunds() {
  const list = useLoad(() => api<{ id: string; businessName: string; totalMinor: number; createdAt: string }[]>('/admin/refunds'), []);
  return (
    <section>
      <h2>Refunds due</h2>
      <p className="muted">Make the refund with the payment provider or seller first, then record it here.</p>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <ul className="list">{list.data!.map((r) => (
        <li key={r.id}><span>{r.businessName} · {inr(r.totalMinor)} · ordered {date(r.createdAt)} <small>{r.id}</small></span>
          <button className="ghost" onClick={() => { if (confirm('Has this money been returned?')) act(api(`/admin/refunds/${r.id}/done`, 'POST'), list.reload); }}>Record as refunded</button></li>
      ))}</ul> : <p className="muted">None.</p>}</State>
    </section>
  );
}

function Analytics() {
  const data = useLoad(() => api<{ totals: Record<string, number>; newAccountsByWeek: { week: string; accounts: number }[] }>('/admin/analytics'), []);
  const words = (k: string) => k.replace(/([A-Z]|\d+)/g, ' $1').toLowerCase();
  return (
    <section>
      <h2>Product analytics</h2>
      <State data={data.data} error={data.error}>{() => <>
        <div className="stats">{Object.entries(data.data!.totals).map(([k, v]) => <div key={k}><b>{v}</b><span>{words(k)}</span></div>)}</div>
        <table><thead><tr><th>Week of</th><th>New accounts</th></tr></thead><tbody>{data.data!.newAccountsByWeek.map((w) => <tr key={w.week}><td>{date(w.week)}</td><td>{w.accounts}</td></tr>)}</tbody></table>
      </>}</State>
    </section>
  );
}

function AuditLog() {
  const list = useLoad(() => api<{ createdAt: string; userId: string | null; action: string; detail: string | null }[]>('/admin/audit'), []);
  return (
    <section>
      <details><summary>Audit log (latest 200)</summary>
        <State data={list.data} error={list.error}>{() => list.data!.length ? <table><tbody>{list.data!.map((e, i) => (
          <tr key={i}><td>{new Date(e.createdAt).toLocaleString()}</td><td>{e.action}</td><td><small>{e.userId ?? 'system'} {e.detail}</small></td></tr>
        ))}</tbody></table> : <Empty title="No entries" />}</State>
      </details>
    </section>
  );
}

export function AdminPage() {
  return <><h1>Administration</h1><SupportQueue /><Flags /><Articles /><Catalogue /><NewChallenge /><Approvals /><Reports /><Refunds /><Users /><Plans /><Analytics /><AuditLog /></>;
}
