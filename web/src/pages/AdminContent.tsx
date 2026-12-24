import { useState } from 'react';
import { api } from '../api';
import type { Species } from '../types';
import { Field, Form, Options, State, label, text, useLoad } from '../ui';
import { Thread } from './Help';

interface Article { id: string; topic: string; title: string; body: string; source: string | null; published: boolean }
export const TOPICS = ['TREES', 'BIRDS', 'BUTTERFLIES', 'INSECTS', 'POLLINATORS', 'MAMMALS', 'REPTILES', 'AMPHIBIANS', 'FUNGI', 'FERNS_AND_MOSSES', 'GRASSES', 'FORESTS', 'WETLANDS', 'GRASSLANDS', 'ECOLOGY', 'CLIMATE', 'CONSERVATION'];

export function Flags() {
  const flags = useLoad(() => api<{ key: string; enabled: boolean }[]>('/admin/flags'));
  return (
    <section><h2>Features</h2>
      <State data={flags.data} error={flags.error}>{() => <>{flags.data!.map((f) => (
        <label key={f.key} className="check"><input type="checkbox" checked={f.enabled} onChange={async (e) => { await api(`/admin/flags/${f.key}`, 'PUT', { enabled: e.target.checked }); flags.reload(); }} /> {label(f.key.toUpperCase())}</label>
      ))}</>}</State>
      <p className="muted">People see a change after they reload the app.</p>
    </section>
  );
}

export function SupportQueue() {
  const tickets = useLoad(() => api<{ id: string; subject: string }[]>('/admin/support'));
  const [open, setOpen] = useState('');
  return (
    <section><h2>Support requests waiting</h2>
      <State data={tickets.data} error={tickets.error}>{() => tickets.data!.length ? <ul className="list">{tickets.data!.map((t) => (
        <li key={t.id}><div><button className="link" onClick={() => setOpen(open === t.id ? '' : t.id)}>{t.subject}</button>
          {open === t.id && <Thread staff base={`/admin/support/${t.id}`} onSent={tickets.reload} />}</div></li>
      ))}</ul> : <p className="muted">None.</p>}</State>
    </section>
  );
}

export function Articles() {
  const list = useLoad(() => api<Article[]>('/admin/articles'));
  const [edit, setEdit] = useState<Article>();
  return (
    <section><h2>Encyclopedia articles</h2>
      <ul className="list">{list.data?.map((a) => <li key={a.id}><div><strong>{a.title}</strong><small>{label(a.topic)} · {a.published ? 'Published' : 'Draft'}</small></div><button className="ghost" onClick={() => setEdit(a)}>Edit</button></li>)}</ul>
      <Form key={edit?.id ?? 'new'} submit={edit ? 'Save article' : 'Add article'} onSubmit={async (v) => {
        await api(edit ? `/admin/articles/${edit.id}` : '/admin/articles', edit ? 'PUT' : 'POST', { topic: v.topic, title: v.title, body: v.body, source: text(v.source), published: v.published === 'on' });
        setEdit(undefined); list.reload();
      }}>
        <div className="grid2"><Field label="Title"><input name="title" required maxLength={150} defaultValue={edit?.title} /></Field>
          <Field label="Topic"><select name="topic" defaultValue={edit?.topic}><Options values={TOPICS} /></select></Field></div>
        <Field label="Text"><textarea name="body" required maxLength={20000} defaultValue={edit?.body} /></Field>
        <Field label="Source and licence (needed to publish)"><input name="source" maxLength={500} defaultValue={edit?.source ?? ''} /></Field>
        <label className="check"><input type="checkbox" name="published" defaultChecked={edit?.published} /> Published</label>
      </Form>
    </section>
  );
}

const tri = (v: boolean | null | undefined) => (v === true ? 'yes' : v === false ? 'no' : '');
const fromTri = (v: string) => (v === 'yes' ? true : v === 'no' ? false : null);

export function Catalogue() {
  const list = useLoad(() => api<Species[]>('/species'));
  const [id, setId] = useState('');
  const s = list.data?.find((x) => x.id === id);
  return (
    <section><h2>Plant catalogue</h2>
      <Field label="Entry"><select value={id} onChange={(e) => setId(e.target.value)}><option value="">New plant</option>{list.data?.map((x) => <option key={x.id} value={x.id}>{x.commonName}</option>)}</select></Field>
      <Form key={id} submit="Save plant" onSubmit={async (v) => {
        await api(id ? `/admin/species/${id}` : '/admin/species', id ? 'PUT' : 'POST', {
          commonName: v.commonName, scientificName: v.scientificName, family: v.family, regionalNames: v.regionalNames,
          category: v.category, nativeRange: v.nativeRange, sunlight: v.sunlight, waterIntervalDays: Number(v.water),
          difficulty: v.difficulty, edible: v.edible === 'on', pollinatorFriendly: v.pollinators === 'on',
          toxicToPets: fromTri(v.pets), toxicToHumans: fromTri(v.people), toxicityNote: text(v.note), sowMonths: v.sowMonths,
          description: v.description, expertReviewed: v.reviewed === 'on',
        });
        list.reload();
      }}>
        <div className="grid2">
          <Field label="Common name"><input name="commonName" required defaultValue={s?.commonName} /></Field>
          <Field label="Scientific name"><input name="scientificName" required defaultValue={s?.scientificName} /></Field>
          <Field label="Family"><input name="family" required defaultValue={s?.family} /></Field>
          <Field label="Regional names"><input name="regionalNames" defaultValue={s?.regionalNames} /></Field>
          <Field label="Category"><select name="category" defaultValue={s?.category}><Options values={['HERB', 'VEGETABLE', 'FRUIT', 'FLOWER', 'INDOOR', 'SUCCULENT', 'TREE', 'SHRUB', 'CLIMBER']} /></select></Field>
          <Field label="Native range"><input name="nativeRange" required defaultValue={s?.nativeRange} /></Field>
          <Field label="Sunlight"><select name="sunlight" defaultValue={s?.sunlight}><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
          <Field label="Water every (days)"><input name="water" type="number" min="1" max="90" required defaultValue={s?.waterIntervalDays} /></Field>
          <Field label="Difficulty"><select name="difficulty" defaultValue={s?.difficulty}><Options values={['EASY', 'MODERATE', 'HARD']} /></select></Field>
          <Field label="Sowing months (1,2,3)"><input name="sowMonths" pattern="[0-9,]*" defaultValue={s?.sowMonths} /></Field>
          <Field label="Toxic to pets"><select name="pets" defaultValue={tri(s?.toxicToPets)}><option value="">Not assessed</option><option value="yes">Yes</option><option value="no">No</option></select></Field>
          <Field label="Toxic to people"><select name="people" defaultValue={tri(s?.toxicToHumans)}><option value="">Not assessed</option><option value="yes">Yes</option><option value="no">No</option></select></Field>
        </div>
        <Field label="Safety note"><input name="note" defaultValue={s?.toxicityNote ?? ''} /></Field>
        <Field label="Description"><textarea name="description" required defaultValue={s?.description} /></Field>
        <label className="check"><input type="checkbox" name="edible" defaultChecked={s?.edible} /> Edible</label>
        <label className="check"><input type="checkbox" name="pollinators" defaultChecked={s?.pollinatorFriendly} /> Visited by pollinators</label>
        <label className="check"><input type="checkbox" name="reviewed" defaultChecked={s?.reviewStatus === 'EXPERT_REVIEWED'} /> Reviewed by a qualified expert</label>
      </Form>
    </section>
  );
}

export function NewChallenge() {
  return (
    <section><h2>New challenge</h2>
      <Form submit="Create challenge" onSubmit={(v) => api('/admin/challenges', 'POST', { ...v, target: Number(v.target) })}>
        <div className="grid2"><Field label="Title"><input name="title" required maxLength={100} /></Field>
          <Field label="Counts"><select name="metric"><Options values={['CARE', 'JOURNAL', 'OBSERVATION']} /></select></Field>
          <Field label="Target"><input name="target" type="number" min="1" max="1000" required /></Field>
          <Field label="Starts"><input name="startsOn" type="date" required /></Field>
          <Field label="Ends"><input name="endsOn" type="date" required /></Field></div>
        <Field label="Description"><input name="description" required maxLength={500} /></Field>
      </Form>
    </section>
  );
}
