import { useState, type MouseEvent, type PointerEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import type { Species } from '../types';
import { Field, State, useLoad } from '../ui';
import { arrange, crowded, shoppingList, type Item } from '../planning';
import { inr } from '../money';
import { t } from '../i18n';

/** Plants to buy, pots and soil they need, tools and upkeep. Prices are whatever the person enters. */
function Shopping({ items, species }: { items: Item[]; species: Species[] }) {
  const [prices, setPrices] = useState<Record<string, number>>({});
  const rows = shoppingList(items, species);
  if (!rows.length) return null;
  const soil = rows.reduce((sum, r) => sum + r.count * (r.s?.minPotLitres ?? 0), 0);
  const total = rows.reduce((sum, r) => sum + r.count * (prices[r.name] ?? 0), 0);
  return (
    <section><h2>{t('Shopping list and upkeep')}</h2>
      <ul className="list">{rows.map((r) => (
        <li key={r.name}><div><strong>{r.count} × {r.name}</strong>
          <small>{r.s?.minPotLitres ? `pots of at least ${r.s.minPotLitres} litres` : 'planting space to suit'}{r.s && ` · water about every ${r.s.waterIntervalDays} days`}{r.s?.fertilizeIntervalDays ? ` · feed every ${r.s.fertilizeIntervalDays} days` : ''}{r.s?.pruneIntervalDays ? ` · prune every ${r.s.pruneIntervalDays} days` : ''}</small></div>
          <input aria-label={`Price of one ${r.name} in rupees`} type="number" min="0" placeholder={t('₹ each')} onChange={(e) => setPrices({ ...prices, [r.name]: Number(e.target.value) })} /></li>
      ))}</ul>
      {soil > 0 && <p>{t('Potting mix: about')}{' '}{soil}{' '}{t('litres in total.')}</p>}
      <p>{t('Tools: watering can, hand trowel, pruning scissors, gloves.')}</p>
      {total > 0 && <p>{t('Plants, at your prices:')}{' '}<strong>{inr(Math.round(total * 100))}</strong></p>}
      <ol><li>{t('Check drainage and where the sun falls.')}</li><li>{t('Set out pots as in the plan before filling them.')}</li><li>{t('Fill, plant at the same depth as before, and water in.')}</li><li>{t('Add the plants to your garden to get care reminders.')}</li></ol>
    </section>
  );
}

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
      <svg className="plan" viewBox={`${-r} ${-r - 1.5} ${2 * r} ${2 * r + 1.5}`} role="img" aria-label={t('Three-dimensional view of the plan')}>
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
      <Field label={t('Rotate')}><input type="range" min="0" max="360" value={angle} onChange={(e) => setAngle(Number(e.target.value))} /></Field>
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
  const [drag, setDrag] = useState<number | null>(null);
  const [wanted, setWanted] = useState<string[]>([]);
  const at = (e: MouseEvent | PointerEvent, svg: SVGSVGElement) => {
    const p = new DOMPoint(e.clientX, e.clientY).matrixTransform(svg.getScreenCTM()!.inverse());
    return { x: Math.round(Math.min(design.widthM, Math.max(0, p.x)) * 100) / 100, y: Math.round(Math.min(design.depthM, Math.max(0, p.y)) * 100) / 100 };
  };
  const set = (change: Partial<Design>) => { setDesign({ ...design, ...change }); setMessage(''); };
  const size = (v: string) => Math.min(200, Math.max(0.5, Number(v) || 0.5));

  function place(e: MouseEvent<SVGSVGElement>) {
    // A click that ends a drag lands on a circle and must not add another plant.
    if ((e.target as Element).tagName === 'circle') return;
    const s = species.data?.find((x) => x.id === pick);
    set({ items: [...design.items, { label: s?.commonName ?? 'Pot', speciesId: s?.id ?? null, ...at(e, e.currentTarget) }] });
  }
  const move = (e: PointerEvent<SVGSVGElement>) => {
    if (drag === null) return;
    const to = at(e, e.currentTarget);
    set({ items: design.items.map((i, n) => (n === drag ? { ...i, ...to } : i)) });
  };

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
      <p><Link to={`/gardens/${id}`}>{t('← Garden')}</Link></p>
      <h1>{t('Garden designer')}</h1>
      <State data={saved.data} error={saved.error}>{() => (
        <div className="actions">
          {saved.data!.map((d) => <button key={d.id} className={design.id === d.id ? '' : 'ghost'} onClick={() => setDesign(d)}>{d.name}</button>)}
          <button className="ghost" onClick={() => setDesign(BLANK)}>{t('New plan')}</button>
        </div>
      )}</State>
      <div className="grid2">
        <Field label={t('Plan name')}><input value={design.name} maxLength={100} onChange={(e) => set({ name: e.target.value })} /></Field>
        <Field label={t('Plant to place')}><select value={pick} onChange={(e) => setPick(e.target.value)}><option value="">{t('Empty pot')}</option>
          {species.data?.map((s) => <option key={s.id} value={s.id}>{s.commonName}</option>)}</select></Field>
        <Field label={t('Width (m)')}><input type="number" min="0.5" max="200" step="0.5" value={design.widthM} onChange={(e) => set({ widthM: size(e.target.value) })} /></Field>
        <Field label={t('Depth (m)')}><input type="number" min="0.5" max="200" step="0.5" value={design.depthM} onChange={(e) => set({ depthM: size(e.target.value) })} /></Field>
      </div>
      <div className="actions">
        <button className={three ? 'ghost' : ''} onClick={() => setThree(false)}>{t('Plan')}</button>
        <button className={three ? '' : 'ghost'} onClick={() => setThree(true)}>{t('3D view')}</button>
      </div>
      {three ? <View3D design={design} category={(s) => species.data?.find((x) => x.id === s)?.category} /> : (
        <svg className="plan" viewBox={`0 0 ${design.widthM} ${design.depthM}`} onClick={place} onPointerMove={move} onPointerUp={() => setDrag(null)} onPointerLeave={() => setDrag(null)} style={{ touchAction: 'none' }} role="img" aria-label={t('Garden plan. Select to place a plant, or drag one to move it.')}>
          <rect width={design.widthM} height={design.depthM} fill="var(--card)" stroke="var(--green)" strokeWidth="0.03" />
          {design.items.map((i, n) => (
            <circle key={n} cx={i.x} cy={i.y} r={Math.max(design.widthM, design.depthM) / 45} fill="var(--leaf)" style={{ cursor: 'grab' }} onPointerDown={() => setDrag(n)}><title>{i.label}</title></circle>
          ))}
        </svg>
      )}
      <ul className="list">{design.items.map((i, n) => (
        <li key={n}><div><strong>{i.label}</strong><small>{i.x}{' '}{t('m across,')}{' '}{i.y}{' '}{t('m down')}</small></div>
          <button className="ghost" onClick={() => set({ items: design.items.filter((_, k) => k !== n) })}>{t('Remove')}</button></li>
      ))}</ul>
      {design.warnings?.map((w) => <p key={w} className="banner">{w}</p>)}
      {crowded(design.items, species.data ?? []).map((w) => <p key={w} className="banner">{w}</p>)}
      <details><summary>{t('Suggest a layout')}</summary>
        <p className="muted">{t('Pick plants. They are set out by rough spacing, tallest along the top edge (north). This replaces what is on the plan.')}</p>
        <div className="actions">{species.data?.map((x) => <label key={x.id} className="check"><input type="checkbox" checked={wanted.includes(x.id)} onChange={(e) => setWanted(e.target.checked ? [...wanted, x.id] : wanted.filter((w) => w !== x.id))} /> {x.commonName}</label>)}</div>
        <button type="button" disabled={!wanted.length} onClick={() => {
          const result = arrange(species.data!.filter((x) => wanted.includes(x.id)), design.widthM, design.depthM);
          set({ items: result.items });
          if (result.left) setMessage(`${result.left} plant(s) did not fit.`);
        }}>{t('Arrange')}</button>
      </details>
      <Shopping items={design.items} species={species.data ?? []} />
      <div className="actions">
        <button onClick={save}>{t('Save plan')}</button>
        {design.id && <button className="danger" onClick={async () => { if (confirm('Delete this plan?')) { await api(`/gardens/${id}/designs/${design.id}`, 'DELETE'); setDesign(BLANK); saved.reload(); } }}>{t('Delete')}</button>}
      </div>
      {message && <p role="status">{message}</p>}
    </>
  );
}
