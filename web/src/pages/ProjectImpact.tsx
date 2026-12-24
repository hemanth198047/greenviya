import { useState } from 'react';
import { api, fetchBlob } from '../api';
import { Field, Form, Options, State, date, label, today, useLoad } from '../ui';

interface Claim { id: string; claimType: string; amount: number; periodEnd: string; method: string; hasEvidence: boolean; submittedBy: string | null; mine: boolean; status: string; checkedByName: string | null; checkNote: string | null }
const TYPES = ['TREES_PLANTED', 'TREES_ALIVE', 'AREA_RESTORED_SQM', 'VOLUNTEER_HOURS', 'WASTE_COLLECTED_KG'];

function Evidence({ path }: { path: string }) {
  const [url, setUrl] = useState('');
  return url ? <img className="evidence" src={url} alt="Evidence for this claim" />
    : <button className="link" onClick={() => fetchBlob(path).then((b) => setUrl(URL.createObjectURL(b))).catch((e: Error) => alert(e.message))}>View evidence photo</button>;
}

export function Impact({ projectId, manage, checker, participant }: { projectId: string; manage: boolean; checker: boolean; participant: boolean }) {
  const base = `/projects/${projectId}/impact`;
  const { data, error, reload } = useLoad(() => api<Claim[]>(base), [projectId]);
  async function upload(claimId: string, file?: File) {
    if (!file) return;
    const form = new FormData();
    form.append('file', file);
    await api(`${base}/${claimId}/evidence`, 'POST', form).then(reload).catch((e: Error) => alert(e.message));
  }
  return (
    <section>
      <h2>Impact</h2>
      <p className="muted">Figures are reported by the project. "Checked" means a second person on the project reviewed one. It is not independent certification.</p>
      <State data={data} error={error}>{() => data!.length ? <>{data!.map((c) => (
        <article key={c.id} className="card">
          <h3>{c.amount.toLocaleString()} · {label(c.claimType)}</h3>
          <small>Up to {date(c.periodEnd)} · reported by {c.submittedBy ?? 'a former member'} · {c.status === 'SELF_REPORTED' ? 'Self reported' : `${label(c.status)} by ${c.checkedByName}`}</small>
          <p>How it was measured: {c.method}</p>
          {c.checkNote && <p>Review note: {c.checkNote}</p>}
          {c.hasEvidence && participant && <Evidence path={`${base}/${c.id}/evidence`} />}
          {!c.hasEvidence && c.mine && manage && c.status === 'SELF_REPORTED' && <Field label="Add an evidence photo"><input type="file" accept="image/jpeg,image/png" onChange={(e) => upload(c.id, e.target.files?.[0])} /></Field>}
          {checker && !c.mine && c.status === 'SELF_REPORTED' && <Form submit="Save review" onSubmit={async (v) => { await api(`${base}/${c.id}/review`, 'PUT', v); reload(); }}>
            <Field label="Result (cannot be changed later)"><select name="status"><Options values={['CHECKED', 'DISPUTED']} /></select></Field>
            <Field label="What did you check?"><input name="note" required maxLength={1000} /></Field>
          </Form>}
        </article>
      ))}</> : <p className="muted">No figures reported yet.</p>}</State>
      {manage && <Form submit="Report a figure" onSubmit={async (v) => { await api(base, 'POST', { ...v, amount: Number(v.amount) }); reload(); }}>
        <div className="grid2">
          <Field label="What"><select name="claimType"><Options values={TYPES} /></select></Field>
          <Field label="Amount"><input name="amount" type="number" min={0.01} step="0.01" required /></Field>
          <Field label="As of"><input name="periodEnd" type="date" max={today()} defaultValue={today()} required /></Field>
        </div>
        <Field label="How was it measured?"><textarea name="method" required maxLength={1000} /></Field>
      </Form>}
    </section>
  );
}
