import { CommunityImpact } from './Open';
import { Specialists } from './Security';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { PlannerSection } from './Planner';
import { Dictate, ReadAloud } from './Voice';
import { prepareImage } from '../image';
import type { Species } from '../types';
import { Empty, Field, Form, Options, State, date, label, useLoad } from '../ui';
import { t } from '../i18n';

interface Identification { candidates: { commonName: string; scientificName: string; confidencePercent: number; why: string }[]; note: string }
interface Proposal { title: string; dueOn: string }
interface Recommendation { species: Species; reasons: string[]; cautions: string[]; resources: string; calendar: string }

export function IdentifyPage() {
  const [result, setResult] = useState<Identification>();
  const [status, setStatus] = useState('');
  async function run(files: File[]) {
    if (!files.length) return;
    setResult(undefined);
    setStatus('Looking at your photo…');
    try {
      const body = new FormData();
      for (const file of files.slice(0, 4)) body.append('file', (await prepareImage(file)).get('file')!);
      setResult(await api<Identification>('/identify', 'POST', body));
      setStatus('');
    } catch (e) {
      setStatus((e as Error).message);
    }
  }
  return (
    <>
      <h1>{t('Identify a plant')}</h1>
      <p className="muted">{t('Your photo is sent to the AI service this server uses. Location data is removed.')}</p>
      <Field label={t('Up to four photos of the same plant: leaf, flower, whole plant')}><input type="file" accept="image/jpeg,image/png" multiple onChange={(e) => { run(Array.from(e.target.files ?? [])); e.target.value = ''; }} /></Field>
      {status && <p role="status">{status}</p>}
      {result && <>
        <p className="banner">{result.note}</p>
        <div className="cards">{result.candidates.map((c) => <article key={c.scientificName} className="card">
          <h3>{c.commonName}</h3><p><i>{c.scientificName}</i></p><small>{t('About')}{' '}{c.confidencePercent}% · {c.why}</small></article>)}</div>
        {result.candidates.length > 0 && <Link className="button" to="/gardens">{t('Add it to a garden')}</Link>}
      </>}
    </>
  );
}

export function CompanionPage() {
  const history = useLoad(() => api<{ role: string; content: string }[]>('/companion'));
  const [proposals, setProposals] = useState<Proposal[]>([]);
  const [draft, setDraft] = useState('');
  const [sources, setSources] = useState<{ ref: string; title: string; path: string; expertReviewed: boolean }[]>([]);
  const [photo, setPhoto] = useState<File>();
  return (
    <>
      <h1>{t('Nature companion')}</h1>
      <Specialists />
      <p className="muted">{t('Answers can be wrong. Your question, plant list and due tasks are sent to the AI service this server uses.')}</p>
      <State data={history.data} error={history.error}>{() => history.data!.length ? (
        <ul className="list">{history.data!.map((m, i) => <li key={i}><div><small>{m.role === 'user' ? 'You' : 'Companion'}</small><p className="pre">{m.content}</p>{m.role !== 'user' && <ReadAloud text={m.content} />}</div></li>)}</ul>
      ) : <Empty title={t('Ask about your garden')}><p>{t('For example: why are my rose leaves turning yellow?')}</p></Empty>}</State>
      {proposals.length > 0 && <section><h2>{t('Suggested tasks')}</h2><ul className="list">{proposals.map((p) => (
        <li key={p.title}><div><strong>{p.title}</strong><small>{date(p.dueOn)}</small></div>
          <button onClick={async () => { await api('/tasks', 'POST', p); setProposals(proposals.filter((x) => x !== p)); }}>{t('Add task')}</button></li>
      ))}</ul></section>}
      {sources.length > 0 && <p className="muted">{t('Looked up:')} {sources.map((x) => <span key={x.ref}><Link to={x.path}>{x.title}</Link>{x.expertReviewed ? '' : ` (${t('not expert reviewed')})`} </span>)}</p>}
      <Form submit="Ask" onSubmit={async (v) => {
        let body: unknown = { message: v.message };
        if (photo) { const form = await prepareImage(photo); form.append('message', v.message); body = form; }
        const a = await api<{ proposedTasks: Proposal[]; sources: typeof sources }>(photo ? '/companion/photo' : '/companion', 'POST', body);
        setProposals(a.proposedTasks); setSources(a.sources); setDraft(''); setPhoto(undefined); history.reload();
      }}>
        <Field label={t('Add a photo (optional)')}><input type="file" accept="image/*" onChange={(e) => setPhoto(e.target.files?.[0])} /></Field>
        <Field label={t('Your question')}><textarea name="message" required maxLength={2000} value={draft} onChange={(e) => setDraft(e.target.value)} /></Field>
        <Dictate onText={setDraft} />
      </Form>
      {!!history.data?.length && <button className="link" onClick={async () => { if (confirm('Clear the conversation?')) { await api('/companion', 'DELETE'); setProposals([]); history.reload(); } }}>{t('Clear conversation')}</button>}
      <PlannerSection />
    </>
  );
}

export function RecommendPage() {
  const [goal, setGoal] = useState('ANY');
  const [only, setOnly] = useState({ fragrant: false, privacy: false, shade: false });
  const [region, setRegion] = useState('');
  const query = `goal=${goal}&fragrant=${only.fragrant}&privacy=${only.privacy}&shade=${only.shade}&nativeTo=${encodeURIComponent(region)}`;
  const { data, error } = useLoad(() => api<Recommendation[]>(`/recommendations?${query}`), [query]);
  return (
    <>
      <h1>{t('What should I grow?')}</h1>
      <p className="muted">{t('Based on your space and household in Settings.')}</p>
      <Field label={t('Goal')}><select value={goal} onChange={(e) => setGoal(e.target.value)}><Options values={['ANY', 'FOOD', 'POLLINATORS', 'LOW_MAINTENANCE']} /></select></Field>
      <div className="actions">{(['fragrant', 'privacy', 'shade'] as const).map((k) => <label key={k} className="check"><input type="checkbox" checked={only[k]} onChange={(e) => setOnly({ ...only, [k]: e.target.checked })} /> {t(k === 'fragrant' ? 'Fragrant' : k === 'privacy' ? 'Privacy screen' : 'Copes with shade')}</label>)}</div>
      <Field label={t('Native to (region)')}><input value={region} maxLength={40} onChange={(e) => setRegion(e.target.value)} /></Field>
      <State data={data} error={error}>{() => data!.length ? <div className="cards">{data!.map((r) => (
        <article key={r.species.id} className="card">
          <h3>{r.species.commonName}</h3><small>{label(r.species.sunlight)}{' '}{t('sun')}</small>
          <ul>{r.reasons.map((x) => <li key={x}>{x}</li>)}</ul>
          <small className="muted">{r.resources} {r.calendar}</small>
          {r.cautions.map((x) => <small key={x} className="advice">{x}</small>)}
        </article>
      ))}</div> : <Empty title={t('No match')}><p>{t('Try another goal or update your sunlight in Settings.')}</p></Empty>}</State>
    </>
  );
}

export function ImpactPage() {
  const { data, error } = useLoad(() => api<Record<string, number> & { basis: string }>('/impact'));
  const items: [string, string][] = [['plantsGrowing', 'Plants growing'], ['treesPlanted', 'Trees planted'], ['gardenAreaSqm', 'Garden area (m²)'], ['foodHarvestedKg', 'Food harvested (kg)'], ['compostKg', 'Compost produced (kg)'], ['wasteDivertedKg', 'Waste diverted (kg)']];
  return (
    <>
      <h1>{t('My impact')}</h1>
      <State data={data} error={error}>{() => <>
        <div className="stats">{items.map(([k, n]) => <div key={k}><b>{Math.round((data![k] as number) * 100) / 100}</b><span>{n}</span></div>)}</div>
        <p className="muted">{data!.basis}{t('. Counts cover gardens you own.')}</p>
        <CommunityImpact />
        <button className="ghost" onClick={() => window.print()}>{t('Print or save as PDF')}</button>
      </>}</State>
    </>
  );
}
