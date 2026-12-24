import { useState, type MouseEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import type { Species } from '../types';
import { Field, State, useLoad } from '../ui';

interface Item { label: string; speciesId: string | null; x: number; y: number }
interface Design { id?: string; name: string; widthM: number; depthM: number; items: Item[]; warnings?: string[] }
const BLANK: Design = { name: 'My plan', widthM: 3, depthM: 2, items: [] };

/** A simple rotatable projection of the plan. Shapes and heights are indicative, not botanical. */
function View3D({ design, category }: { design: Design; category: (id: string | null) => string | undefined }) {
  const [angle, setAngle] = useState(35);
  const a = (angle * Math.PI) / 180;
  const project = (x: number, y: number, z = 0) => {
    const dx = x - design.widthM / 2, dy = y - design.depthM / 2;
    return [dx * Math.cos(a) - dy * Math.sin(a), (dx * Math.sin(a) + dy * Math.cos(a)) * 0.5 - z * 0.85] as const;
  };
  const r = Math.hypot(design.widthM, design.depthM) / 2 + 0.3;
  const ground = [[0, 0], [design.widthM, 0], [design.widthM, design.depthM], [0, design.depthM]].map(([x, y]) => project(x, y).join(',')).join(' ');
  const height = (i: Item) => ({ TREE: 2.2, SHRUB: 1, CLIMBER: 1.4 }[category(i.speciesId) ?? ''] ?? 0.45);
  const sorted = [...design.items].sort((p, q) => project(p.x, p.y)[1] - project(q.x, q.y)[1]);
  return (
    <>
      <svg className="plan" viewBox={`${-r} ${-r - 1.5} ${2 * r} ${2 * r + 1.5}`} role="img" aria-label="Three-dimensional view of the plan">
        <polygon points={ground} fill="var(--card)" stroke="var(--green)" strokeWidth="0.03" />
        {sorted.map((i, n) => {
          const h = height(i), base = project(i.x, i.y), top = project(i.x, i.y, h);
          return (
            <g key={n}>
              <line x1={base[0]} y1={base[1]} x2={top[0]} y2={top[1]} stroke="#7a5b3a" strokeWidth="0.06" />
              <circle cx={top[0]} cy={top[1]} r={Math.min(0.55, 0.15 + h * 0.18)} fill="var(--leaf)" opacity="0.85"><title>{i.label}</title></circle>
            </g>
          );
        })}
      </svg>
      <Field label="Rotate"><input type="range" min="0" max="360" value={angle} onChange={(e) => setAngle(Number(e.target.value))} /></Field>
    </>
  );
}

export function DesignerPage() {
  const { id } = useParams();
  const saved = useLoad(() => api<Design[]>(`/gardens/${id}/designs`), [id]);
  const species = useLoad(() => api<Species[]>('/species'));
  const [design, setDesign] = useState<Design>(BLANK);
  const [pick, setPick] = useState('');
  const [three, setThree] = useState(false);
  const [message, setMessage] = useState('');
  const set = (change: Partial<Design>) => { setDesign({ ...design, ...change }); setMessage(''); };
  const size = (v: string) => Math.min(200, Math.max(0.5, Number(v) || 0.5));

  function place(e: MouseEvent<SVGSVGElement>) {
    const svg = e.currentTarget;
    const at = new DOMPoint(e.clientX, e.clientY).matrixTransform(svg.getScreenCTM()!.inverse());
    if (at.x < 0 || at.y < 0 || at.x > design.widthM || at.y > design.depthM) return;
    const s = species.data?.find((x) => x.id === pick);
    set({ items: [...design.items, { label: s?.commonName ?? 'Pot', speciesId: s?.id ?? null, x: Math.round(at.x * 10) / 10, y: Math.round(at.y * 10) / 10 }] });
  }

  async function save() {
    try {
      const body = { name: design.name, widthM: design.widthM, depthM: design.depthM, items: design.items };
      const newId = design.id ?? (await api<{ id: string }>(`/gardens/${id}/designs`, 'POST', body)).id;
      if (design.id) await api(`/gardens/${id}/designs/${design.id}`, 'PUT', body);
      const list = await api<Design[]>(`/gardens/${id}/designs`);
      setDesign(list.find((d) => d.id === newId)!);
      saved.reload();
      setMessage('Saved.');
    } catch (e) {
      setMessage((e as Error).message);
    }
  }

  return (
    <>
      <p><Link to={`/gardens/${id}`}>← Garden</Link></p>
      <h1>Garden designer</h1>
      <State data={saved.data} error={saved.error}>{() => (
        <div className="actions">
          {saved.data!.map((d) => <button key={d.id} className={design.id === d.id ? '' : 'ghost'} onClick={() => setDesign(d)}>{d.name}</button>)}
          <button className="ghost" onClick={() => setDesign(BLANK)}>New plan</button>
        </div>
      )}</State>
      <div className="grid2">
        <Field label="Plan name"><input value={design.name} maxLength={100} onChange={(e) => set({ name: e.target.value })} /></Field>
        <Field label="Plant to place"><select value={pick} onChange={(e) => setPick(e.target.value)}><option value="">Empty pot</option>
          {species.data?.map((s) => <option key={s.id} value={s.id}>{s.commonName}</option>)}</select></Field>
        <Field label="Width (m)"><input type="number" min="0.5" max="200" step="0.5" value={design.widthM} onChange={(e) => set({ widthM: size(e.target.value) })} /></Field>
        <Field label="Depth (m)"><input type="number" min="0.5" max="200" step="0.5" value={design.depthM} onChange={(e) => set({ depthM: size(e.target.value) })} /></Field>
      </div>
      <div className="actions">
        <button className={three ? 'ghost' : ''} onClick={() => setThree(false)}>Plan</button>
        <button className={three ? '' : 'ghost'} onClick={() => setThree(true)}>3D view</button>
      </div>
      {three ? <View3D design={design} category={(s) => species.data?.find((x) => x.id === s)?.category} /> : (
        <svg className="plan" viewBox={`0 0 ${design.widthM} ${design.depthM}`} onClick={place} role="img" aria-label="Garden plan. Select to place a plant.">
          <rect width={design.widthM} height={design.depthM} fill="var(--card)" stroke="var(--green)" strokeWidth="0.03" />
          {design.items.map((i, n) => (
            <circle key={n} cx={i.x} cy={i.y} r={Math.max(design.widthM, design.depthM) / 45} fill="var(--leaf)"><title>{i.label}</title></circle>
          ))}
        </svg>
      )}
      <ul className="list">{design.items.map((i, n) => (
        <li key={n}><div><strong>{i.label}</strong><small>{i.x} m across, {i.y} m down</small></div>
          <button className="ghost" onClick={() => set({ items: design.items.filter((_, k) => k !== n) })}>Remove</button></li>
      ))}</ul>
      {design.warnings?.map((w) => <p key={w} className="banner">{w}</p>)}
      <div className="actions">
        <button onClick={save}>Save plan</button>
        {design.id && <button className="danger" onClick={async () => { if (confirm('Delete this plan?')) { await api(`/gardens/${id}/designs/${design.id}`, 'DELETE'); setDesign(BLANK); saved.reload(); } }}>Delete</button>}
      </div>
      {message && <p role="status">{message}</p>}
    </>
  );
}
