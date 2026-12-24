import { useState } from 'react';
import { api, fetchBlob } from '../api';
import { inr, toMinor } from '../money';
import { Field, Form, State, date, label, useLoad } from '../ui';

interface Programme { id: string; name: string; objective: string; budgetMinor: number | null; startsOn: string; endsOn: string; allocatedMinor: number; projects: number }
interface Result { projectId: string; project: string; status: string; allocatedMinor: number | null; trees: number; treesChecked: number; treesAlive: number; volunteerHours: number; checkedFigures: number; selfReportedFigures: number }

async function download(path: string) {
  const url = URL.createObjectURL(await fetchBlob(path));
  const a = document.createElement('a');
  a.href = url;
  a.download = 'programme-report.csv';
  a.click();
  URL.revokeObjectURL(url);
}

function Detail({ base }: { base: string }) {
  const rows = useLoad(() => api<Result[]>(`${base}/projects`), [base]);
  const projects = useLoad(() => api<{ id: string; name: string }[]>('/projects'), []);
  return (
    <>
      <State data={rows.data} error={rows.error}>{() => rows.data!.length ? <table>
        <thead><tr><th>Project</th><th>Status</th><th>Allocated</th><th>Trees alive / checked / registered</th><th>Hours</th><th>Figures checked / self reported</th></tr></thead>
        <tbody>{rows.data!.map((r) => <tr key={r.projectId}><td>{r.project}</td><td>{label(r.status)}</td><td>{r.allocatedMinor == null ? '–' : inr(r.allocatedMinor)}</td><td>{r.treesAlive} / {r.treesChecked} / {r.trees}</td><td>{r.volunteerHours}</td><td>{r.checkedFigures} / {r.selfReportedFigures}</td></tr>)}</tbody>
      </table> : <p className="muted">No projects invited yet.</p>}</State>
      <button className="ghost" onClick={() => download(`${base}/report.csv`).catch((e: Error) => alert(e.message))}>Download report</button>
      <Form submit="Invite project" onSubmit={async (v) => { await api(`${base}/projects`, 'POST', { projectId: v.projectId, allocatedMinor: v.amount ? toMinor(v.amount) : null }); rows.reload(); }}>
        <div className="grid2">
          <Field label="Project"><select name="projectId" required><option value="">Choose</option>{projects.data?.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></Field>
          <Field label="Amount set aside (₹, record only)"><input name="amount" type="number" min={0} step="0.01" /></Field>
        </div>
      </Form>
    </>
  );
}

export function Programmes({ orgId }: { orgId: string }) {
  const base = `/organizations/${orgId}/programmes`;
  const list = useLoad(() => api<Programme[]>(base), [orgId]);
  const [open, setOpen] = useState('');
  return (
    <section>
      <h2>CSR and impact programmes</h2>
      <p className="muted">Amounts are records for your reporting. Greenviya does not move this money or certify a CSR filing.</p>
      <State data={list.data} error={list.error}>{() => <>{list.data!.map((p) => (
        <article key={p.id} className="card">
          <h3>{p.name}</h3>
          <small>{date(p.startsOn)} to {date(p.endsOn)} · {p.projects} accepted project(s) · {inr(p.allocatedMinor)} set aside{p.budgetMinor != null ? ` of ${inr(p.budgetMinor)}` : ''}</small>
          <p>{p.objective}</p>
          <button className="ghost" aria-expanded={open === p.id} onClick={() => setOpen(open === p.id ? '' : p.id)}>{open === p.id ? 'Close' : 'Open'}</button>
          {open === p.id && <Detail base={`${base}/${p.id}`} />}
        </article>
      ))}</>}</State>
      <Form submit="Create programme" onSubmit={async (v) => { await api(base, 'POST', { name: v.name, objective: v.objective, budgetMinor: v.budget ? toMinor(v.budget) : null, startsOn: v.startsOn, endsOn: v.endsOn }); list.reload(); }}>
        <Field label="Name"><input name="name" required maxLength={120} /></Field>
        <Field label="Objective"><textarea name="objective" required maxLength={1000} /></Field>
        <div className="grid2">
          <Field label="Budget (₹)"><input name="budget" type="number" min={0} step="0.01" /></Field>
          <Field label="Starts"><input name="startsOn" type="date" required /></Field>
          <Field label="Ends"><input name="endsOn" type="date" required /></Field>
        </div>
      </Form>
    </section>
  );
}

export function Sponsorships({ projectId }: { projectId: string }) {
  const list = useLoad(() => api<{ programmeId: string; organization: string; programme: string; objective: string; allocatedMinor: number | null; status: string }[]>(`/projects/${projectId}/sponsorships`), [projectId]);
  const answer = (id: string, accept: boolean) => api(`/projects/${projectId}/sponsorships/${id}`, 'PUT', { accept }).then(list.reload).catch((e: Error) => alert(e.message));
  return (
    <section>
      <h2>Programme invitations</h2>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <>{list.data!.map((s) => (
        <article key={s.programmeId} className="card">
          <h3>{s.organization}: {s.programme}</h3>
          <small>{label(s.status)}{s.allocatedMinor != null ? ` · ${inr(s.allocatedMinor)} recorded` : ''}</small>
          <p>{s.objective}</p>
          <p className="muted">Accepting shares this project's tree, volunteer-hour and figure totals with them.</p>
          <div className="actions">
            {s.status !== 'ACCEPTED' && <button onClick={() => answer(s.programmeId, true)}>Accept</button>}
            {s.status !== 'DECLINED' && <button className="ghost" onClick={() => answer(s.programmeId, false)}>{s.status === 'ACCEPTED' ? 'Stop sharing' : 'Decline'}</button>}
          </div>
        </article>
      ))}</> : <p className="muted">No invitations.</p>}</State>
    </section>
  );
}
