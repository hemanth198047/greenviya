import { useState } from 'react';
import { api } from '../api';
import { MapView } from '../MapView';
import { Field, Form, State, num, text, useLoad } from '../ui';
import { t as tr } from '../i18n';
import { Safeguards } from './Restoration';

export interface Site { id: string; name: string; boundary: number[][]; areaSqm: number; soilNotes: string | null; waterSource: string | null; accessNotes: string | null }
interface Plan { id: string; name: string; spacingM: number; usablePercent: number; totalTrees: number; estimatedCost: number | null; currency: string; species: { name: string; sharePercent: number; trees: number; nativeRange: string | null; reviewStatus: string | null }[] }

/** One "latitude, longitude" pair per line. */
function parsePoints(value: string) {
  return value.split('\n').map((l) => l.trim()).filter(Boolean).map((line) => {
    const parts = line.split(/[,\s]+/).map(Number);
    if (parts.length !== 2 || parts.some((n) => !Number.isFinite(n))) throw new Error(`"${line}" is not "latitude, longitude"`);
    return parts;
  });
}

function Builder({ base, manage }: { base: string; manage: boolean }) {
  const plans = useLoad(() => api<Plan[]>(`${base}/plans`), [base]);
  const trees = useLoad(() => api<{ id: string; commonName: string }[]>('/species?category=TREE'), []);
  const [rows, setRows] = useState(3);
  return (
    <div>
      <h4>{tr('Forest Builder')}</h4>
      <p className="muted">{tr('Counts follow from area and spacing. Ask a local ecologist which species suit this site before planting.')}</p>
      <State data={plans.data} error={plans.error}>{() => <>{plans.data!.map((p) => (
        <article key={p.id} className="card">
          <h3>{p.name}</h3>
          <small>{p.totalTrees.toLocaleString()}{' '}{tr('trees ·')}{' '}{p.spacingM}{' '}{tr('m spacing ·')}{' '}{p.usablePercent}{tr('% of the area')}{p.estimatedCost != null ? ` · about ${p.currency} ${p.estimatedCost.toLocaleString()} for saplings` : ''}</small>
          <table><thead><tr><th>{tr('Species')}</th><th>{tr('Share')}</th><th>{tr('Trees')}</th><th>{tr('Native range in catalogue')}</th></tr></thead>
            <tbody>{p.species.map((s) => <tr key={s.name}><td>{s.name}</td><td>{s.sharePercent}%</td><td>{s.trees}</td><td>{s.nativeRange ? `${s.nativeRange}${s.reviewStatus === 'UNREVIEWED' ? ' (unreviewed)' : ''}` : 'Not known'}</td></tr>)}</tbody></table>
        </article>
      ))}</>}</State>
      {manage && <Form submit="Create plan" onSubmit={async (v) => {
        const species = Array.from({ length: rows }, (_, i) => ({ speciesId: v[`sp${i}`] || null, name: text(v[`name${i}`]), sharePercent: Number(v[`share${i}`]) })).filter((s) => s.speciesId || s.name);
        await api(`${base}/plans`, 'POST', { name: v.name, spacingM: Number(v.spacingM), usablePercent: Number(v.usablePercent), unitCost: num(v.unitCost), currency: v.currency.toUpperCase(), species });
        plans.reload();
      }}>
        <div className="grid2">
          <Field label={tr('Plan name')}><input name="name" required maxLength={100} /></Field>
          <Field label={tr('Spacing between trees (m)')}><input name="spacingM" type="number" step="0.1" min={0.3} required /></Field>
          <Field label={tr('Plantable share of area (%)')}><input name="usablePercent" type="number" min={1} max={100} defaultValue={80} required /></Field>
          <Field label={tr('Cost per sapling')}><input name="unitCost" type="number" step="0.01" min={0.01} /></Field>
          <Field label={tr('Currency')}><input name="currency" defaultValue="INR" minLength={3} maxLength={3} required /></Field>
        </div>
        {Array.from({ length: rows }, (_, i) => (
          <div className="grid2" key={i}>
            <Field label={`Species ${i + 1} from catalogue`}><select name={`sp${i}`}><option value="">{tr('Other')}</option>{trees.data?.map((t) => <option key={t.id} value={t.id}>{t.commonName}</option>)}</select></Field>
            <Field label={tr('Or type a name')}><input name={`name${i}`} maxLength={120} /></Field>
            <Field label={tr('Share (%)')}><input name={`share${i}`} type="number" min={1} max={100} /></Field>
          </div>
        ))}
        <button type="button" className="ghost" onClick={() => setRows(rows + 1)}>{tr('Add a species row')}</button>
      </Form>}
    </div>
  );
}

export function Sites({ projectId, manage, participant }: { projectId: string; manage: boolean; participant: boolean }) {
  const { data, error, reload } = useLoad(() => api<Site[]>(`/projects/${projectId}/sites`), [projectId]);
  const [open, setOpen] = useState('');
  return (
    <section>
      <h2>{tr('Sites')}</h2>
      <State data={data} error={error}>{() => <>
        {participant && <MapView pins={data!.filter((s) => s.boundary.length).map((s) => ({ id: s.id, title: s.name, lat: s.boundary.reduce((a, p) => a + p[0], 0) / s.boundary.length, lon: s.boundary.reduce((a, p) => a + p[1], 0) / s.boundary.length }))} />}
        {!data!.length && <p className="muted">{tr('No sites yet.')}</p>}
        {data!.map((s) => (
          <article key={s.id} className="card">
            <h3>{s.name}</h3>
            <small>{tr('About')}{' '}{s.areaSqm.toLocaleString()}{' '}{tr('m² (estimate, not a survey)')}</small>
            {s.soilNotes && <p>{tr('Soil:')}{' '}{s.soilNotes}</p>}
            {s.waterSource && <p>{tr('Water:')}{' '}{s.waterSource}</p>}
            {s.accessNotes && <p>{tr('Access:')}{' '}{s.accessNotes}</p>}
            {participant && <details><summary>{tr('Assessment and safeguards')}</summary><Safeguards base={`/projects/${projectId}/sites/${s.id}`} manage={manage} /></details>}
            <button className="ghost" aria-expanded={open === s.id} onClick={() => setOpen(open === s.id ? '' : s.id)}>{tr('Planting plans')}</button>
            {open === s.id && <Builder base={`/projects/${projectId}/sites/${s.id}`} manage={manage} />}
          </article>
        ))}
      </>}</State>
      {manage && <Form submit="Add site" onSubmit={async (v) => {
        await api(`/projects/${projectId}/sites`, 'POST', { name: v.name, boundary: parsePoints(v.boundary), soilNotes: text(v.soilNotes), waterSource: text(v.waterSource), accessNotes: text(v.accessNotes) });
        reload();
      }}>
        <Field label={tr('Site name')}><input name="name" required maxLength={100} /></Field>
        <Field label={tr('Boundary corners, one \'latitude, longitude\' per line, in order')}><textarea name="boundary" required placeholder={'12.9716, 77.5946\n12.9716, 77.5956\n12.9724, 77.5956'} /></Field>
        <div className="grid2">
          <Field label={tr('Soil')}><input name="soilNotes" maxLength={500} /></Field>
          <Field label={tr('Water source')}><input name="waterSource" maxLength={200} /></Field>
          <Field label={tr('Access')}><input name="accessNotes" maxLength={500} /></Field>
        </div>
      </Form>}
    </section>
  );
}
