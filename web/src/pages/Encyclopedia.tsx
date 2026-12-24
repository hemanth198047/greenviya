import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import type { Species } from '../types';
import { Empty, State, label, useLoad } from '../ui';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const toxic = (v: boolean | null) => (v === null ? 'Not assessed' : v ? 'Toxic' : 'Not listed as toxic');

export function EncyclopediaPage() {
  const [q, setQ] = useState('');
  const [category, setCategory] = useState('');
  const { data, error } = useLoad(() => api<Species[]>(`/species?q=${encodeURIComponent(q)}`), [q]);
  const categories = [...new Set(data?.map((s) => s.category))].sort();
  const shown = data?.filter((s) => !category || s.category === category);
  return (
    <>
      <h1>Nature encyclopedia</h1>
      <p className="muted">Starter plant catalogue. Entries are not yet expert reviewed.</p>
      <input type="search" aria-label="Search plants" placeholder="Search by common, scientific or regional name" value={q} onChange={(e) => setQ(e.target.value)} />
      <div className="actions">{['', ...categories].map((c) => <button key={c} className={category === c ? '' : 'ghost'} onClick={() => setCategory(c)}>{c ? label(c) : 'All'}</button>)}</div>
      <State data={data} error={error}>{() => shown!.length ? (
        <div className="cards">{shown!.map((s) => (
          <Link key={s.id} to={`/explore/${s.id}`} className="card">
            <h3>{s.commonName}</h3><p><i>{s.scientificName}</i></p>
            <small>{label(s.category)} · {label(s.difficulty)}</small>
          </Link>
        ))}</div>
      ) : <Empty title="No matches" />}</State>
      <Articles />
    </>
  );
}

function Articles() {
  const { data } = useLoad(() => api<{ id: string; topic: string; title: string; body: string; source: string }[]>('/articles'));
  if (!data?.length) return null;
  return (
    <section><h2>Nature articles</h2>{data.map((a) => (
      <details key={a.id}><summary>{a.title} · {label(a.topic)}</summary><p className="pre">{a.body}</p><small>Source: {a.source}</small></details>
    ))}</section>
  );
}

export function SpeciesDetailPage() {
  const { id } = useParams();
  const species = useLoad(() => api<Species>(`/species/${id}`), [id]);
  const all = useLoad(() => api<Species[]>('/species'));
  const s = species.data;
  return (
    <State data={s} error={species.error}>{() => {
      const sow = s!.sowMonths.split(',').map(Number).filter(Boolean).map((m) => MONTHS[m - 1]).join(', ');
      const related = all.data?.filter((o) => o.id !== s!.id && (o.family === s!.family || o.category === s!.category)).slice(0, 8);
      return (
        <>
          <p><Link to="/explore">← All plants</Link></p>
          <h1>{s!.commonName}</h1>
          <p><i>{s!.scientificName}</i> · {s!.family}{s!.regionalNames && ` · also ${s!.regionalNames}`}</p>
          <p>{s!.description}</p>
          {s!.reviewStatus !== 'REVIEWED' && <p className="banner">Not yet expert reviewed. Check before relying on it, especially for safety.</p>}
          <ul className="list">
            <li><strong>Light</strong><small>{label(s!.sunlight)}</small></li>
            <li><strong>Water</strong><small>About every {s!.waterIntervalDays} days; check the soil first</small></li>
            <li><strong>Difficulty</strong><small>{label(s!.difficulty)}</small></li>
            <li><strong>Native range</strong><small>{s!.nativeRange}</small></li>
            {sow && <li><strong>Sowing months</strong><small>{sow}</small></li>}
            <li><strong>Pets</strong><small>{toxic(s!.toxicToPets)}</small></li>
            <li><strong>People</strong><small>{toxic(s!.toxicToHumans)}</small></li>
            {s!.toxicityNote && <li><strong>Safety note</strong><small className="advice">{s!.toxicityNote}</small></li>}
            {s!.pollinatorFriendly && <li><strong>Pollinators</strong><small>Visited by pollinators</small></li>}
          </ul>
          {!!related?.length && <><h2>Related</h2><div className="actions">{related.map((o) => <Link key={o.id} to={`/explore/${o.id}`}>{o.commonName}</Link>)}</div></>}
        </>
      );
    }}</State>
  );
}
