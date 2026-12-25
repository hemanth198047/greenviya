import { Picture } from './Shared';
import QRCode from 'qrcode';
import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, fetchBlob } from '../api';
import { Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import type { Site } from './Sites';
import { t as tr } from '../i18n';
import { Survival, TreeCare } from './Restoration';

interface Tree { id: string; tag: string; speciesName: string; plantedOn: string; lastChecked: string | null; alive: boolean | null; health: string | null; heightCm: number | null }
interface Summary { registered: number; checked: number; alive: number; dead: number; dueForCheck: number }

async function download(projectId: string) {
  const url = URL.createObjectURL(await fetchBlob(`/projects/${projectId}/trees/export`));
  const a = document.createElement('a');
  a.href = url;
  a.download = 'trees.csv';
  a.click();
  URL.revokeObjectURL(url);
}

/** Puts the same address as the QR label on an NFC sticker. Only browsers with Web NFC offer this (Chrome on Android). */
async function writeTag(projectId: string, tag: string) {
  const NDEFReader = (window as unknown as { NDEFReader: new () => { write(m: { records: { recordType: string; data: string }[] }): Promise<void> } }).NDEFReader;
  try {
    alert(tr('Hold the tag to the back of the phone.'));
    await new NDEFReader().write({ records: [{ recordType: 'url', data: `${location.origin}/projects/${projectId}?tree=${encodeURIComponent(tag)}` }] });
    alert(tr('Tag written.'));
  } catch (e) {
    alert((e as Error).message);
  }
}

/** Printable QR labels. Scanning one opens that tree for someone who may see it. */
function Labels({ projectId, trees }: { projectId: string; trees: Tree[] }) {
  const [labels, setLabels] = useState<{ tag: string; species: string; src: string }[]>([]);
  async function make() {
    setLabels(await Promise.all(trees.slice(0, 100).map(async (t) => ({
      tag: t.tag, species: t.speciesName,
      src: await QRCode.toDataURL(`${location.origin}/projects/${projectId}?tree=${encodeURIComponent(t.tag)}`, { margin: 2, width: 240 }),
    }))));
  }
  return (
    <>
      <div className="actions">
        <button className="ghost" onClick={make}>{tr('Make QR labels')}{trees.length > 100 ? ' (first 100)' : ''}</button>
        {labels.length > 0 && <button onClick={() => window.print()}>{tr('Print')}</button>}
        {'NDEFReader' in window && trees.length > 0 && <select aria-label={tr('Write an NFC tag')} value="" onChange={(e) => writeTag(projectId, e.target.value)}>
          <option value="">{tr('Write an NFC tag')}</option>{trees.slice(0, 100).map((x) => <option key={x.tag} value={x.tag}>{x.tag}</option>)}</select>}
      </div>
      {labels.length > 0 && <div className="labels">{labels.map((l) => (
        <figure key={l.tag}><img src={l.src} alt={`QR label for ${l.tag}`} width="120" height="120" /><figcaption><strong>{l.tag}</strong> {l.species}</figcaption></figure>
      ))}</div>}
    </>
  );
}

function TreeList({ projectId, manage, onChange }: { projectId: string; manage: boolean; onChange: () => void }) {
  const [due, setDue] = useState(false);
  const [open, setOpen] = useState('');
  const [params, setParams] = useSearchParams();
  const tag = params.get('tree');
  const trees = useLoad(() => api<Tree[]>(`/projects/${projectId}/trees?due=${due}`), [projectId, due]);
  const sites = useLoad(() => api<Site[]>(`/projects/${projectId}/sites`), [projectId]);
  return (
    <>
      <label className="check"><input type="checkbox" checked={due} onChange={(e) => setDue(e.target.checked)} />{' '}{tr('Only trees due for a check')}</label>
      {tag && <p className="banner">{tr('Showing tree')}{' '}{tag}. <button className="link" onClick={() => setParams({})}>{tr('Show all')}</button></p>}
      <State data={trees.data} error={trees.error}>{() => trees.data!.length ? (
        <ul className="list">{trees.data!.filter((t) => !tag || t.tag === tag).map((t) => (
          <li key={t.id}>
            <div><strong>{t.tag}</strong> {t.speciesName}
              <small>{tr('Planted')}{' '}{date(t.plantedOn)}{t.lastChecked ? ` · checked ${date(t.lastChecked)}: ${t.alive ? 'alive' : 'dead'}${t.health ? `, ${label(t.health)}` : ''}${t.heightCm != null ? `, ${t.heightCm} cm` : ''}` : ' · never checked'}</small>
            </div>
            {open === t.id && <Picture kind="tree" id={t.id} canEdit />}
            <button className="ghost" aria-expanded={open === t.id} onClick={() => setOpen(open === t.id ? '' : t.id)}>{tr('Record a check')}</button>
            {open === t.id && <TreeCare projectId={projectId} treeId={t.id} dead={t.alive === false} manage={manage} onChange={() => { trees.reload(); onChange(); }} />}
            {open === t.id && <Form submit="Save check" onSubmit={async (v) => {
              await api(`/projects/${projectId}/trees/${t.id}/checks`, 'POST', { checkedOn: v.checkedOn, alive: v.alive === 'yes', health: v.health || null, heightCm: num(v.heightCm), notes: text(v.notes) });
              setOpen(''); trees.reload(); onChange();
            }}>
              <div className="grid2">
                <Field label={tr('Date')}><input name="checkedOn" type="date" max={today()} defaultValue={today()} required /></Field>
                <Field label={tr('Alive?')}><select name="alive"><option value="yes">{tr('Yes')}</option><option value="no">{tr('No')}</option></select></Field>
                <Field label={tr('Health')}><select name="health"><option value="">{tr('Not judged')}</option><Options values={['GOOD', 'FAIR', 'POOR']} /></select></Field>
                <Field label={tr('Height (cm)')}><input name="heightCm" type="number" min={0} step="0.1" /></Field>
              </div>
              <Field label={tr('Notes')}><input name="notes" maxLength={500} /></Field>
            </Form>}
          </li>
        ))}</ul>
      ) : <p className="muted">{due ? 'Nothing is due.' : 'No trees registered yet.'}</p>}</State>
      {manage && <>
        {trees.data && trees.data.length > 0 && <Labels projectId={projectId} trees={trees.data} />}
        <button className="ghost" onClick={() => download(projectId).catch((e: Error) => alert(e.message))}>{tr('Download CSV')}</button>
        <Form submit="Register trees" onSubmit={async (v) => {
          await api(`/projects/${projectId}/trees`, 'POST', { siteId: v.siteId || null, speciesName: v.speciesName, tagPrefix: v.tagPrefix, count: Number(v.count), plantedOn: v.plantedOn, latitude: num(v.latitude), longitude: num(v.longitude) });
          trees.reload(); onChange();
        }}>
          <div className="grid2">
            <Field label={tr('Species')}><input name="speciesName" required maxLength={120} /></Field>
            <Field label={tr('How many')}><input name="count" type="number" min={1} max={500} defaultValue={1} required /></Field>
            <Field label={tr('Tag prefix (letters, numbers, -)')}><input name="tagPrefix" required maxLength={20} pattern="[A-Za-z0-9\-]+" /></Field>
            <Field label={tr('Planted on')}><input name="plantedOn" type="date" max={today()} defaultValue={today()} required /></Field>
            <Field label={tr('Site')}><select name="siteId" required><option value="">{tr('Choose')}</option>{sites.data?.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</select></Field>
            <Field label={tr('Latitude')}><input name="latitude" type="number" step="any" min={-90} max={90} /></Field>
            <Field label={tr('Longitude')}><input name="longitude" type="number" step="any" min={-180} max={180} /></Field>
          </div>
        </Form>
      </>}
    </>
  );
}

export function Trees({ projectId, manage, participant, target }: { projectId: string; manage: boolean; participant: boolean; target: number | null }) {
  const sum = useLoad(() => api<Summary>(`/projects/${projectId}/trees/summary`), [projectId]);
  return (
    <section>
      <h2>{tr('Trees')}</h2>
      <State data={sum.data} error={sum.error}>{() => {
        const s = sum.data!;
        return (
          <div className="stats">
            <div><b>{s.registered}</b><span>{tr('registered')}{target != null ? ` of ${target}` : ''}</span></div>
            <div><b>{s.checked ? `${Math.round((s.alive / s.checked) * 100)}%` : '–'}</b><span>{tr('alive, of')}{' '}{s.checked}{' '}{tr('checked')}</span></div>
            <div><b>{s.dueForCheck}</b><span>{tr('due for a check')}</span></div>
          </div>
        );
      }}</State>
      <Survival projectId={projectId} manage={manage} version={sum.data?.registered ?? 0} />
      {participant ? <TreeList projectId={projectId} manage={manage} onChange={sum.reload} /> : <p className="muted">{tr('Individual trees are visible to project participants.')}</p>}
    </section>
  );
}
