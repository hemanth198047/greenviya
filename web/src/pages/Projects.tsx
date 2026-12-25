import { ProjectEdit } from './Open';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import { Empty, Field, Form, Options, State, date, label, num, text, useLoad } from '../ui';
import { Sponsorships } from './Csr';
import { Activities } from './Volunteering';
import { Impact } from './ProjectImpact';
import { Sites } from './Sites';
import { Trees } from './Trees';
import { t } from '../i18n';
import { PlanBoard } from './Restoration';

export interface Project { id: string; organization: string | null; name: string; goal: string; description: string | null; category: string; locality: string | null; visibility: string; status: string; targetTrees: number | null }
export interface Detail { project: Project; role: 'LEAD' | 'MANAGER' | 'CHECKER' | null; participant: boolean }
const CATEGORIES = ['TREE_PLANTING', 'MINI_FOREST', 'LAKE', 'BIODIVERSITY', 'CLEANUP', 'SOIL', 'WATER', 'OTHER'];
const STATUSES = ['PLANNING', 'ACTIVE', 'MAINTENANCE', 'COMPLETED'];

export function ProjectsPage() {
  const nav = useNavigate();
  const [q, setQ] = useState('');
  const list = useLoad(() => api<Project[]>(`/projects?q=${encodeURIComponent(q)}`), [q]);
  const orgs = useLoad(() => api<{ id: string; name: string; role: string }[]>('/organizations'), []);
  return (
    <>
      <h1>{t('Restoration projects')}</h1>
      <div className="actions"><Link className="button" to="/volunteering">{t('My volunteering')}</Link></div>
      <Field label={t('Search by name or place')}><input value={q} onChange={(e) => setQ(e.target.value)} /></Field>
      <State data={list.data} error={list.error}>{() => list.data!.length ? (
        <div className="cards">{list.data!.map((p) => (
          <Link key={p.id} to={`/projects/${p.id}`} className="card">
            <h3>{p.name}</h3>
            <small>{label(p.category)} · {label(p.status)}{p.locality ? ` · ${p.locality}` : ''}</small>
            <p>{p.goal}</p>
          </Link>
        ))}</div>
      ) : <Empty title={t('No projects yet')} />}</State>
      <section>
        <h2>{t('Start a project')}</h2>
        <Form submit="Create project" onSubmit={async (v) => {
          const r = await api<{ id: string }>('/projects', 'POST', { ...v, orgId: v.orgId || null, locality: text(v.locality), description: text(v.description), targetTrees: num(v.targetTrees) });
          nav(`/projects/${r.id}`);
        }}>
          <Field label={t('Name')}><input name="name" required maxLength={120} /></Field>
          <Field label={t('Goal')}><input name="goal" required maxLength={500} /></Field>
          <Field label={t('Description')}><textarea name="description" maxLength={4000} /></Field>
          <div className="grid2">
            <Field label={t('Type')}><select name="category"><Options values={CATEGORIES} /></select></Field>
            <Field label={t('Who can see it')}><select name="visibility"><Options values={['PUBLIC', 'PRIVATE']} /></select></Field>
            <Field label={t('Locality')}><input name="locality" maxLength={120} /></Field>
            <Field label={t('Tree target')}><input name="targetTrees" type="number" min={0} /></Field>
            <Field label={t('Run by')}><select name="orgId"><option value="">{t('Me')}</option>{orgs.data?.filter((o) => o.role !== 'MEMBER').map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}</select></Field>
          </div>
        </Form>
      </section>
    </>
  );
}

function Updates({ id, manage }: { id: string; manage: boolean }) {
  const list = useLoad(() => api<{ id: string; author: string | null; body: string; createdAt: string }[]>(`/projects/${id}/updates`), [id]);
  return (
    <section>
      <h2>{t('Updates')}</h2>
      <State data={list.data} error={list.error}>{() => list.data!.length
        ? <>{list.data!.map((u) => <article key={u.id} className="card"><small>{u.author ?? 'Former member'} · {date(u.createdAt)}</small><p className="pre">{u.body}</p></article>)}</>
        : <p className="muted">{t('No updates yet.')}</p>}</State>
      {manage && <Form submit="Post update" onSubmit={async (v) => { await api(`/projects/${id}/updates`, 'POST', v); list.reload(); }}>
        <Field label={t('What happened?')}><textarea name="body" required maxLength={2000} /></Field>
      </Form>}
    </section>
  );
}

function Team({ id }: { id: string }) {
  const list = useLoad(() => api<{ userId: string; displayName: string; role: string }[]>(`/projects/${id}/team`), [id]);
  return (
    <section>
      <h2>{t('Team')}</h2>
      <State data={list.data} error={list.error}>{() => <ul className="list">{list.data!.map((m) => <li key={m.userId}><span>{m.displayName}</span><span className="muted">{label(m.role)}</span></li>)}</ul>}</State>
      <Form submit="Add to team" onSubmit={async (v) => { await api(`/projects/${id}/team`, 'POST', v); list.reload(); }}>
        <div className="grid2">
          <Field label={t('Their account email')}><input name="email" type="email" required /></Field>
          <Field label={t('Role')}><select name="role"><Options values={['MANAGER', 'CHECKER']} /></select></Field>
        </div>
      </Form>
    </section>
  );
}

export function ProjectPage() {
  const { id = '' } = useParams();
  const { data, error, reload } = useLoad(() => api<Detail>(`/projects/${id}`), [id]);
  return (
    <State data={data} error={error}>{() => {
      const { project: p, role, participant } = data!;
      const manage = role === 'LEAD' || role === 'MANAGER';
      return (
        <>
          <h1>{p.name}</h1>
          <small>{label(p.category)} · {label(p.visibility)}{p.organization ? ` · ${p.organization}` : ''}{p.locality ? ` · ${p.locality}` : ''}</small>
          <p><strong>{t('Goal:')}</strong> {p.goal}</p>
          {p.description && <p className="pre">{p.description}</p>}
          {manage ? (
            <Field label={t('Status')}><select value={p.status} onChange={(e) => api(`/projects/${id}/status`, 'PUT', { status: e.target.value }).then(reload).catch((x: Error) => alert(x.message))}><Options values={STATUSES} /></select></Field>
          ) : <p className="muted">{t('Status:')}{' '}{label(p.status)}</p>}
          {manage && <ProjectEdit project={p} done={reload} />}
          <Sites projectId={id} manage={manage} participant={participant} />
          <Trees projectId={id} manage={manage} participant={participant} target={p.targetTrees} />
          {participant && <PlanBoard projectId={id} manage={manage} />}
          <Activities projectId={id} manage={manage} />
          <Impact projectId={id} manage={manage} checker={role === 'CHECKER'} participant={participant} />
          <Updates id={id} manage={manage} />
          {manage && <Sponsorships projectId={id} />}
          {role === 'LEAD' && <Team id={id} />}
        </>
      );
    }}</State>
  );
}

