import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, fetchBlob } from '../api';
import { prepareImage } from '../image';
import { Field, Form, Options, State, date, label, text, today, useLoad } from '../ui';
import { t } from '../i18n';
import { weight } from '../units';

const fail = (e: Error) => alert(e.message);
const useExpert = () => useLoad(() => api<{ expert: boolean }>('/me/id'), []).data?.expert ?? false;

export function AuthImage({ path, alt }: { path: string; alt: string }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    let made = '';
    let live = true;
    fetchBlob(path).then((b) => { if (live) { made = URL.createObjectURL(b); setUrl(made); } }).catch(() => {});
    return () => { live = false; if (made) URL.revokeObjectURL(made); };
  }, [path]);
  return url ? <img src={url} alt={alt} /> : null;
}

const KINDS = ['BIRD', 'BUTTERFLY', 'INSECT', 'FUNGUS', 'MAMMAL', 'REPTILE', 'AMPHIBIAN', 'ECOSYSTEM', 'SOIL', 'WATER'];
const LEVELS = ['CHILD', 'GENERAL', 'ADVANCED'];
interface Topic { id: string; kind: string; title: string; readingLevel: string; body: string; referencesText: string; author: string | null; hasPhoto: boolean }

export function Topics() {
  const [kind, setKind] = useState('');
  const [level, setLevel] = useState('');
  const expert = useExpert();
  const list = useLoad(() => api<Topic[]>(`/topics?kind=${kind}&level=${level}`), [kind, level]);
  return (
    <section><h2>{t('Beyond plants')}</h2>
      <div className="grid2">
        <select aria-label={t('Kind')} value={kind} onChange={(e) => setKind(e.target.value)}><option value="">{t('All kinds')}</option><Options values={KINDS} /></select>
        <select aria-label={t('Reading level')} value={level} onChange={(e) => setLevel(e.target.value)}><option value="">{t('Any reading level')}</option><Options values={LEVELS} /></select>
      </div>
      <State data={list.data} error={list.error}>{() => list.data!.length ? <>{list.data!.map((x) => (
        <details key={x.id}><summary>{x.title} · {label(x.kind)}</summary>
          {x.hasPhoto && <AuthImage path={`/topics/${x.id}/photo`} alt={x.title} />}
          <p className="pre">{x.body}</p><small>{t('References:')} {x.referencesText} · {x.author}</small>
        </details>
      ))}</> : <p className="muted">{t('No entries yet. Listed experts write them.')}</p>}</State>
      {expert && <details><summary>{t('Write an entry')}</summary>
        <Form submit={t('Publish entry')} onSubmit={async (v) => { await api('/topics', 'POST', { kind: v.kind, title: v.title, readingLevel: v.readingLevel, body: v.body, references: v.references }); list.reload(); }}>
          <div className="grid2">
            <Field label={t('Kind')}><select name="kind"><Options values={KINDS} /></select></Field>
            <Field label={t('Reading level')}><select name="readingLevel" defaultValue="GENERAL"><Options values={LEVELS} /></select></Field>
          </div>
          <Field label={t('Title')}><input name="title" required maxLength={150} /></Field>
          <Field label={t('Text')}><textarea name="body" required maxLength={8000} /></Field>
          <Field label={t('References')}><textarea name="references" required maxLength={1000} /></Field>
        </Form>
      </details>}
    </section>
  );
}

interface Detail { lifespan: string | null; propagation: string | null; flowering: string | null; soilPreference: string | null; invasiveNote: string | null; reviewedBy: string | null; expertField: string | null }
const FACTS: [keyof Detail & string, string][] = [['lifespan', 'Lifespan'], ['propagation', 'Propagation'], ['flowering', 'Flowering'], ['soilPreference', 'Soil'], ['invasiveNote', 'Invasive status']];

export function SpeciesFacts({ id, name }: { id: string; name: string }) {
  const d = useLoad(() => api<Detail>(`/species/${id}/details`), [id]);
  const expert = useExpert();
  const [match, setMatch] = useState<{ status: string; scientificName: string | null; family: string | null; attribution: string | null }>();
  return (
    <>
      <ul className="list">{FACTS.map(([k, n]) => d.data?.[k] ? <li key={k}><strong>{t(n)}</strong><small>{d.data[k]}</small></li> : null)}</ul>
      {d.data?.reviewedBy && <p className="muted">{t('Reviewed by')} {d.data.reviewedBy} ({d.data.expertField})</p>}
      <button type="button" className="ghost" onClick={() => api<NonNullable<typeof match>>(`/taxonomy?name=${encodeURIComponent(name)}`).then(setMatch).catch(fail)}>{t('Check the name with GBIF')}</button>
      {match && <p className="muted">{match.status === 'OK' ? `${match.scientificName} · ${match.family} · ${match.attribution}` : match.status === 'NOT_CONFIGURED' ? t('The taxonomy service is not configured on this server.') : t('No match was returned.')}</p>}
      {expert && <details><summary>{t('Correct or review this entry')}</summary>
        <Form submit={t('Save review')} onSubmit={async (v) => {
          await api(`/species/${id}/details`, 'PUT', { lifespan: text(v.lifespan), propagation: text(v.propagation), flowering: text(v.flowering), soilPreference: text(v.soilPreference), invasiveNote: text(v.invasiveNote), description: text(v.description), reviewed: v.reviewed === 'on', summary: v.summary });
          d.reload();
        }}>
          {FACTS.map(([k, n]) => <Field key={k} label={t(n)}><input name={k} maxLength={200} /></Field>)}
          <Field label={t('Description')}><textarea name="description" maxLength={4000} /></Field>
          <Field label={t('What you changed and why')}><input name="summary" required maxLength={500} /></Field>
          <label className="check"><input type="checkbox" name="reviewed" /> {t('I have reviewed the whole entry')}</label>
        </Form>
      </details>}
    </>
  );
}

interface Summary { entries: number; careActions: number; observations: number; harvestGrams: number; timeline: { on: string; kind: string; title: string }[] }

export function JournalSummary() {
  const now = today();
  const [year, setYear] = useState(Number(now.slice(0, 4)));
  const [month, setMonth] = useState(Number(now.slice(5, 7)));
  const [words, setWords] = useState('');
  const query = `year=${year}&month=${month}`;
  const s = useLoad(() => api<Summary>(`/journal/summary?${query}`), [query]);
  return (
    <section><h2>{t('Summary and timeline')}</h2>
      <div className="grid2">
        <Field label={t('Year')}><input type="number" min={2000} max={2100} value={year} onChange={(e) => { setYear(Number(e.target.value)); setWords(''); }} /></Field>
        <Field label={t('Month')}><select value={month} onChange={(e) => { setMonth(Number(e.target.value)); setWords(''); }}>
          <option value={0}>{t('Whole year')}</option>
          {Array.from({ length: 12 }, (_, i) => <option key={i} value={i + 1}>{new Date(2000, i).toLocaleString(undefined, { month: 'long' })}</option>)}
        </select></Field>
      </div>
      <State data={s.data} error={s.error}>{() => <>
        <p>{t('Entries')}: {s.data!.entries} · {t('Care actions')}: {s.data!.careActions} · {t('Observations')}: {s.data!.observations} · {t('Harvested')}: {weight(s.data!.harvestGrams)}</p>
        <button type="button" className="ghost" onClick={() => api<{ summary: string }>(`/journal/summary/ai?${query}`, 'POST').then((r) => setWords(r.summary)).catch(fail)}>{t('Write it up with AI')}</button>
        {words && <p className="pre">{words}</p>}
        <ul className="list">{s.data!.timeline.map((x, i) => <li key={i}><small>{date(x.on)} · {label(x.kind)} · {x.title}</small></li>)}</ul>
      </>}</State>
    </section>
  );
}

export function WeeklyBriefing() {
  const b = useLoad(() => api<{ dueThisWeek: number; overdue: number; tasks: number; highlights: string[] }>('/briefing/weekly'), []);
  if (!b.data) return null;
  return (
    <section><h2>{t('Your week')}</h2>
      <p>{t('Care due')}: {b.data.dueThisWeek} · {t('Overdue')}: {b.data.overdue} · {t('Tasks')}: {b.data.tasks}</p>
      <Link to="/tasks">{t('Open tasks')}</Link>
    </section>
  );
}

export function PlacePhotos({ placeId }: { placeId: string }) {
  const [open, setOpen] = useState(false);
  const list = useLoad(() => (open ? api<{ id: string; mine: boolean }[]>(`/places/${placeId}/photos`) : Promise.resolve([])), [placeId, open]);
  return (
    <details onToggle={(e) => setOpen((e.target as HTMLDetailsElement).open)}><summary>{t('Photos')}</summary>
      {list.data?.map((p) => <figure key={p.id}><AuthImage path={`/places/${placeId}/photos/${p.id}`} alt={t('Place')} />
        {p.mine && <button className="link" onClick={() => api(`/places/${placeId}/photos/${p.id}`, 'DELETE').then(list.reload).catch(fail)}>{t('Delete')}</button>}</figure>)}
      <Field label={t('Add a photo')}><input type="file" accept="image/*" onChange={async (e) => {
        const file = e.target.files?.[0];
        if (file) await api(`/places/${placeId}/photos`, 'POST', await prepareImage(file)).then(list.reload).catch(fail);
      }} /></Field>
    </details>
  );
}

export function ObservationTools({ id, mine, hasPhoto, onChange }: { id: string; mine: boolean; hasPhoto: boolean; onChange: () => void }) {
  const expert = useExpert();
  const [guesses, setGuesses] = useState<{ name: string; confidencePercent: number; why: string }[]>();
  return (
    <>
      {mine && hasPhoto && <button className="ghost" onClick={() => api<NonNullable<typeof guesses>>(`/observations/${id}/ai-suggestions`, 'POST').then(setGuesses).catch(fail)}>{t('AI suggestion')}</button>}
      {expert && !mine && <button className="ghost" onClick={() => { const name = prompt(t('Verified name')); if (name?.trim()) api(`/observations/${id}/verification`, 'PUT', { name }).then(onChange).catch(fail); }}>{t('Verify')}</button>}
      {guesses && <small>{guesses.length ? guesses.map((g) => `${g.name} (${g.confidencePercent}%)`).join(', ') : t('No confident match.')}</small>}
    </>
  );
}

export function CitizenScience() {
  async function download() {
    const blob = await fetchBlob('/observations/export');
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'observations.csv';
    a.click();
    URL.revokeObjectURL(url);
  }
  return (
    <section><h2>{t('Citizen science')}</h2>
      <p className="muted">{t('Your records help research most when they reach an open database. Check each site’s rules before uploading.')}</p>
      <button type="button" className="ghost" onClick={() => download().catch(fail)}>{t('Download my records (CSV)')}</button>
      <ul>
        <li><a href="https://www.inaturalist.org" target="_blank" rel="noreferrer">iNaturalist</a></li>
        <li><a href="https://ebird.org" target="_blank" rel="noreferrer">eBird</a></li>
        <li><a href="https://www.gbif.org" target="_blank" rel="noreferrer">GBIF</a></li>
      </ul>
    </section>
  );
}
