import { OrgReport } from './Shared';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { Programmes } from './Csr';
import { Empty, Field, Form, Options, State, date, label, text, useLoad } from '../ui';
import { t as tr } from '../i18n';

interface Org { id: string; name: string; orgType: string; locality: string | null; description: string | null; role: 'OWNER' | 'ADMIN' | 'MEMBER' }
interface Dashboard { members: number; projects: number; trees: number; treesChecked: number; treesAlive: number; volunteerHours: number; checkedClaims: number; selfReportedClaims: number }
const TYPES = ['COMPANY', 'NGO', 'SCHOOL', 'COLLEGE', 'GOVERNMENT', 'COMMUNITY'];

export function OrganizationsPage() {
  const nav = useNavigate();
  const list = useLoad(() => api<Org[]>('/organizations'), []);
  return (
    <>
      <h1>{tr('Organisations and schools')}</h1>
      <State data={list.data} error={list.error}>{() => list.data!.length ? (
        <div className="cards">{list.data!.map((o) => <Link key={o.id} to={`/organizations/${o.id}`} className="card"><h3>{o.name}</h3><small>{label(o.orgType)}{' '}{tr('· you are')}{' '}{label(o.role)}</small></Link>)}</div>
      ) : <Empty title={tr('You are not part of an organisation yet')} />}</State>
      <section>
        <h2>{tr('Join with a code')}</h2>
        <Form submit="Join" onSubmit={async (v) => { const r = await api<{ organizationId: string }>('/organizations/join-by-code', 'POST', v); nav(`/organizations/${r.organizationId}`); }}>
          <Field label={tr('Code')}><input name="code" required /></Field>
        </Form>
      </section>
      <section>
        <h2>{tr('Register an organisation')}</h2>
        <p className="muted">{tr('Organisations are not verified by Greenviya.')}</p>
        <Form submit="Create" onSubmit={async (v) => { const r = await api<Org>('/organizations', 'POST', { ...v, locality: text(v.locality), description: text(v.description) }); nav(`/organizations/${r.id}`); }}>
          <Field label={tr('Name')}><input name="name" required maxLength={120} /></Field>
          <Field label={tr('Type')}><select name="orgType"><Options values={TYPES} /></select></Field>
          <Field label={tr('Locality')}><input name="locality" maxLength={120} /></Field>
          <Field label={tr('About')}><textarea name="description" maxLength={1000} /></Field>
        </Form>
      </section>
    </>
  );
}

function Members({ org }: { org: Org }) {
  const list = useLoad(() => api<{ userId: string; displayName: string; role: string }[]>(`/organizations/${org.id}/members`), [org.id]);
  const [code, setCode] = useState('');
  const act = (userId: string, method: string, body?: unknown) => api(`/organizations/${org.id}/members/${userId}`, method, body).then(list.reload).catch((e: Error) => alert(e.message));
  return (
    <section>
      <h2>{tr('Members')}</h2>
      <button className="ghost" onClick={() => api<{ code: string }>(`/organizations/${org.id}/join-code`, 'POST').then((r) => setCode(r.code)).catch((e: Error) => alert(e.message))}>{tr('New join code')}</button>
      {code && <p className="banner">{tr('Share this code:')}{' '}<strong>{code}</strong>{tr('. It replaces any earlier code.')}</p>}
      <State data={list.data} error={list.error}>{() => <ul className="list">{list.data!.map((m) => (
        <li key={m.userId}>
          <span>{m.displayName} <span className="muted">{label(m.role)}</span></span>
          {m.role !== 'OWNER' && <span className="actions">
            {org.role === 'OWNER' && <button className="link" onClick={() => act(m.userId, 'PUT', { role: m.role === 'ADMIN' ? 'MEMBER' : 'ADMIN' })}>{tr('Make')}{' '}{m.role === 'ADMIN' ? 'member' : 'admin'}</button>}
            <button className="link" onClick={() => { if (confirm(`Remove ${m.displayName}?`)) act(m.userId, 'DELETE'); }}>{tr('Remove')}</button>
          </span>}
        </li>
      ))}</ul>}</State>
    </section>
  );
}

function ClassDetail({ base }: { base: string }) {
  const teams = useLoad(() => api<{ id: string; name: string }[]>(`${base}/teams`), [base]);
  const activities = useLoad(() => api<{ id: string; title: string; instructions: string | null; dueOn: string | null; completedBy: string[] }[]>(`${base}/activities`), [base]);
  return (
    <div>
      <p className="muted">{tr('Use team names only. Do not enter pupils\' names or other personal details.')}</p>
      <State data={activities.data} error={activities.error}>{() => <>{activities.data!.map((a) => (
        <div key={a.id}>
          <h4>{a.title}{a.dueOn ? ` · due ${date(a.dueOn)}` : ''}</h4>
          {a.instructions && <p>{a.instructions}</p>}
          <div className="actions">{teams.data?.map((t) => a.completedBy.includes(t.id)
            ? <span key={t.id} className="banner">✓ {t.name}</span>
            : <button key={t.id} className="ghost" onClick={() => api(`${base}/activities/${a.id}/teams/${t.id}`, 'PUT').then(activities.reload).catch((e: Error) => alert(e.message))}>{tr('Mark')}{' '}{t.name}{' '}{tr('done')}</button>)}</div>
        </div>
      ))}</>}</State>
      <Form submit="Add team" onSubmit={async (v) => { await api(`${base}/teams`, 'POST', v); teams.reload(); }}>
        <Field label={tr('Team name')}><input name="name" required maxLength={40} /></Field>
      </Form>
      <Form submit="Add activity" onSubmit={async (v) => { await api(`${base}/activities`, 'POST', { title: v.title, instructions: text(v.instructions), dueOn: v.dueOn || null }); activities.reload(); }}>
        <Field label={tr('Activity')}><input name="title" required maxLength={120} /></Field>
        <Field label={tr('Instructions')}><textarea name="instructions" maxLength={1000} /></Field>
        <Field label={tr('Due')}><input name="dueOn" type="date" /></Field>
      </Form>
    </div>
  );
}

function Classes({ orgId }: { orgId: string }) {
  const base = `/organizations/${orgId}/classes`;
  const list = useLoad(() => api<{ id: string; name: string; yearLabel: string | null; teams: number; activities: number; completions: number }[]>(base), [orgId]);
  const [open, setOpen] = useState('');
  return (
    <section>
      <h2>{tr('Classes')}</h2>
      <State data={list.data} error={list.error}>{() => <>{list.data!.map((c) => (
        <article key={c.id} className="card">
          <h3>{c.name}{c.yearLabel ? ` · ${c.yearLabel}` : ''}</h3>
          <small>{c.teams}{' '}{tr('teams ·')}{' '}{c.activities}{' '}{tr('activities ·')}{' '}{c.completions}{' '}{tr('completions')}</small>
          <button className="ghost" aria-expanded={open === c.id} onClick={() => { setOpen(open === c.id ? '' : c.id); list.reload(); }}>{open === c.id ? 'Close' : 'Open'}</button>
          {open === c.id && <ClassDetail base={`${base}/${c.id}`} />}
        </article>
      ))}</>}</State>
      <Form submit="Add class" onSubmit={async (v) => { await api(base, 'POST', { name: v.name, yearLabel: text(v.yearLabel) }); list.reload(); }}>
        <div className="grid2">
          <Field label={tr('Class name')}><input name="name" required maxLength={80} /></Field>
          <Field label={tr('School year')}><input name="yearLabel" maxLength={40} /></Field>
        </div>
      </Form>
    </section>
  );
}

export function OrganizationPage() {
  const { id = '' } = useParams();
  const nav = useNavigate();
  const org = useLoad(() => api<Org>(`/organizations/${id}`), [id]);
  const dash = useLoad(() => api<Dashboard>(`/organizations/${id}/dashboard`), [id]);
  async function leave() {
    if (!confirm('Leave this organisation?')) return;
    const me = await api<{ id: string }>('/me/id');
    await api(`/organizations/${id}/members/${me.id}`, 'DELETE');
    nav('/organizations');
  }
  return (
    <State data={org.data} error={org.error}>{() => {
      const o = org.data!;
      return (
        <>
          <h1>{o.name}</h1>
          <small>{label(o.orgType)}{o.locality ? ` · ${o.locality}` : ''}</small>
          {o.description && <p>{o.description}</p>}
          <State data={dash.data} error={dash.error}>{() => {
            const d = dash.data!;
            return (
              <div className="stats">
                <div><b>{d.members}</b><span>{tr('members')}</span></div>
                <div><b>{d.projects}</b><span>{tr('projects')}</span></div>
                <div><b>{d.trees}</b><span>{tr('trees registered')}</span></div>
                <div><b>{d.treesChecked ? `${Math.round((d.treesAlive / d.treesChecked) * 100)}%` : '–'}</b><span>{tr('alive, of')}{' '}{d.treesChecked}{' '}{tr('checked')}</span></div>
                <div><b>{d.volunteerHours}</b><span>{tr('volunteer hours')}</span></div>
                <div><b>{d.checkedClaims}</b><span>{tr('checked figures (')}{d.selfReportedClaims}{' '}{tr('self reported)')}</span></div>
              </div>
            );
          }}</State>
          {o.role !== 'MEMBER' && <OrgReport orgId={id} />}
          {o.role !== 'MEMBER' && <Members org={o} />}
          {o.role !== 'MEMBER' && (o.orgType === 'SCHOOL' || o.orgType === 'COLLEGE') && <Classes orgId={id} />}
          {o.role !== 'MEMBER' && (o.orgType === 'COMPANY' || o.orgType === 'NGO') && <Programmes orgId={id} />}
          {o.role !== 'OWNER' && <button className="danger" onClick={() => leave().catch((e: Error) => alert(e.message))}>{tr('Leave organisation')}</button>}
        </>
      );
    }}</State>
  );
}
