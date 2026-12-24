import { Sightings } from './Platform';
import { CitizenScience, ObservationTools, PlacePhotos } from './Knowledge';
import { useEffect, useMemo, useState } from 'react';
import { api, fetchBlob } from '../api';
import { prepareImage } from '../image';
import { MapView } from '../MapView';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t as tr } from '../i18n';

interface Place { id: string; name: string; category: string; description: string; locality: string | null; latitude: number; longitude: number; accessibility: string | null; visitingInfo: string | null; mine: boolean; favourite: boolean; myVisits: number; distanceKm: number | null }
const CATEGORIES = ['PARK', 'PUBLIC_GARDEN', 'BOTANICAL_GARDEN', 'FOREST', 'TRAIL', 'BIRDWATCHING', 'BUTTERFLY_PARK', 'SANCTUARY', 'NATIONAL_PARK', 'NURSERY', 'COMMUNITY_GARDEN', 'PROJECT', 'EDUCATION_CENTRE'];

function position(): Promise<{ lat: number; lon: number }> {
  return new Promise((resolve, reject) => navigator.geolocation.getCurrentPosition(
    (p) => resolve({ lat: p.coords.latitude, lon: p.coords.longitude }),
    () => reject(new Error('Location was not shared'))));
}

async function report(targetType: string, targetId: string) {
  const reason = prompt('Why are you reporting this?');
  if (reason?.trim()) { await api('/reports', 'POST', { targetType, targetId, reason }); alert('Report recorded.'); }
}

export function PlacesPage() {
  const [q, setQ] = useState('');
  const [category, setCategory] = useState('');
  const [fav, setFav] = useState(false);
  const [near, setNear] = useState<{ lat: number; lon: number }>();
  // Rounded to about 1 km before it leaves the device.
  const [radius, setRadius] = useState('');
  const at = near ? `&lat=${near.lat.toFixed(2)}&lon=${near.lon.toFixed(2)}${radius ? `&radiusKm=${radius}` : ''}` : '';
  const { data, error, reload } = useLoad(() => api<Place[]>(`/places?q=${encodeURIComponent(q)}&category=${category}&favourites=${fav}${at}`), [q, category, fav, at]);
  const pins = useMemo(() => (data ?? []).map((p) => ({ id: p.id, lat: p.latitude, lon: p.longitude, title: p.name })), [data]);
  const run = (p: Promise<unknown>) => p.then(reload).catch((e: Error) => alert(e.message));
  return (
    <>
      <h1>{tr('Nature places')}</h1>
      <p className="muted">{tr('Added by users and not independently verified. Check access rules and hours before you go.')}</p>
      <div className="grid2">
        <input type="search" aria-label={tr('Search places')} placeholder={tr('Name or locality')} value={q} onChange={(e) => setQ(e.target.value)} />
        <select aria-label={tr('Category')} value={category} onChange={(e) => setCategory(e.target.value)}><option value="">{tr('All kinds')}</option><Options values={CATEGORIES} /></select>
      </div>
      <div className="actions">
        <button className="ghost" onClick={() => position().then(setNear).catch((e: Error) => alert(e.message))}>{near ? 'Sorted by distance' : 'Sort by distance'}</button>
        {near && <select aria-label={tr('Distance')} value={radius} onChange={(e) => setRadius(e.target.value)}><option value="">{tr('Any distance')}</option>{[5, 25, 100].map((r) => <option key={r} value={r}>{r} km</option>)}</select>}
        <label className="check"><input type="checkbox" checked={fav} onChange={(e) => setFav(e.target.checked)} />{' '}{tr('Favourites')}</label>
      </div>
      <MapView pins={pins} />
      <State data={data} error={error}>{() => data!.length ? <div className="cards">{data!.map((p) => (
        <article key={p.id} className="card">
          <h3>{p.name}</h3>
          <small>{label(p.category)}{p.locality && ` · ${p.locality}`}{p.distanceKm != null && ` · ${p.distanceKm.toFixed(1)} km`}</small>
          <p>{p.description}</p>
          {p.accessibility && <small>{tr('Access:')}{' '}{p.accessibility}</small>}
          {p.visitingInfo && <small>{tr('Visiting:')}{' '}{p.visitingInfo}</small>}
          {p.myVisits > 0 && <small>{tr('You visited')}{' '}{p.myVisits}{' '}{tr('time(s)')}</small>}
          <PlacePhotos placeId={p.id} />
          <div className="actions">
            <button className="ghost" aria-pressed={p.favourite} onClick={() => run(api(`/places/${p.id}/favourite?on=${!p.favourite}`, 'PUT'))}>{p.favourite ? '★ Saved' : '☆ Save'}</button>
            <button className="ghost" onClick={() => run(api(`/places/${p.id}/visits`, 'POST', { visitedOn: today() }))}>{tr('Visited today')}</button>
            {p.mine ? <button className="link" onClick={() => { if (confirm('Delete this place?')) run(api(`/places/${p.id}`, 'DELETE')); }}>{tr('Delete')}</button>
              : <button className="link" onClick={() => report('PLACE', p.id)}>{tr('Report')}</button>}
          </div>
        </article>
      ))}</div> : <Empty title={tr('No places found')} />}</State>
      <details><summary>{tr('Add a public place')}</summary>
        <p className="muted">{tr('Do not add private homes, or the location of rare wildlife or nests.')}</p>
        <Form submit="Add place" onSubmit={async (v) => { await api('/places', 'POST', { name: v.name, category: v.category, description: v.description, locality: text(v.locality), latitude: num(v.latitude), longitude: num(v.longitude), accessibility: text(v.accessibility), visitingInfo: text(v.visitingInfo) }); reload(); }}>
          <div className="grid2"><Field label={tr('Name')}><input name="name" required /></Field><Field label={tr('Kind')}><select name="category"><Options values={CATEGORIES} /></select></Field>
            <Field label={tr('Latitude')}><input name="latitude" type="number" step="any" min="-90" max="90" required /></Field><Field label={tr('Longitude')}><input name="longitude" type="number" step="any" min="-180" max="180" required /></Field>
            <Field label={tr('Locality')}><input name="locality" /></Field><Field label={tr('Accessibility')}><input name="accessibility" /></Field></div>
          <Field label={tr('Description')}><textarea name="description" required /></Field>
          <Field label={tr('Published visiting information')}><input name="visitingInfo" /></Field>
        </Form>
      </details>
    </>
  );
}

interface Observation { id: string; observer: string; mine: boolean; taxonGroup: string; name: string | null; observedAt: string; latitude: number | null; longitude: number | null; locationProtected: boolean; habitat: string | null; notes: string | null; hasPhoto: boolean; shared: boolean; communityName: string | null; agreeing: number; verifiedName: string | null; verifiedBy: string | null }
const GROUPS = ['BIRD', 'BUTTERFLY', 'INSECT', 'TREE', 'WILDFLOWER', 'FUNGUS', 'MAMMAL', 'REPTILE', 'AMPHIBIAN', 'OTHER'];

function ObservationPhoto({ id }: { id: string }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    let made = '';
    let live = true;
    fetchBlob(`/observations/${id}/photo`).then((b) => { if (live) { made = URL.createObjectURL(b); setUrl(made); } }).catch(() => {});
    return () => { live = false; if (made) URL.revokeObjectURL(made); };
  }, [id]);
  return url ? <img src={url} alt={tr('Observation')} /> : null;
}

export function ObservationsPage() {
  const [mine, setMine] = useState(false);
  const [group, setGroup] = useState('');
  const { data, error, reload } = useLoad(() => api<Observation[]>(`/observations?mine=${mine}&group=${group}`), [mine, group]);
  const checklist = useLoad(() => api<{ name: string; taxonGroup: string; sightings: number }[]>('/observations/checklist'));
  const trends = useLoad(() => api<{ month: number; count: number }[]>('/observations/trends'));
  const pins = useMemo(() => (data ?? []).filter((o) => o.latitude != null && o.longitude != null)
    .map((o) => ({ id: o.id, lat: o.latitude!, lon: o.longitude!, title: o.name ?? label(o.taxonGroup) })), [data]);
  const refresh = () => { reload(); checklist.reload(); trends.reload(); };
  const most = Math.max(1, ...(trends.data ?? []).map((t) => t.count));
  return (
    <>
      <h1>{tr('Biodiversity')}</h1>
      <p className="muted">{tr('Watch without disturbing. Others see shared locations only to about 11 km, and not at all for sensitive species.')}</p>
      <details><summary>{tr('Record an observation')}</summary>
        <Form submit="Save observation" onSubmit={async (v) => {
          const file = (document.getElementById('obs-photo') as HTMLInputElement).files?.[0];
          const where = v.locate === 'on' ? await position() : null;
          const { id } = await api<{ id: string }>('/observations', 'POST', {
            taxonGroup: v.taxonGroup, name: text(v.name), observedAt: new Date(v.observedAt).toISOString(), latitude: where?.lat ?? null, longitude: where?.lon ?? null,
            habitat: text(v.habitat), notes: text(v.notes), shared: v.shared === 'on', sensitive: v.sensitive === 'on',
          });
          if (file) await api(`/observations/${id}/photo`, 'POST', await prepareImage(file)).catch(() => alert('Saved, but the photo could not be uploaded.'));
          refresh();
        }}>
          <div className="grid2">
            <Field label={tr('Group')}><select name="taxonGroup"><Options values={GROUPS} /></select></Field>
            <Field label={tr('Name, if you know it')}><input name="name" /></Field>
            <Field label={tr('When')}><input name="observedAt" type="datetime-local" required /></Field>
            <Field label={tr('Habitat')}><input name="habitat" /></Field>
          </div>
          <Field label={tr('Field notes')}><textarea name="notes" /></Field>
          <Field label={tr('Photo')}><input id="obs-photo" type="file" accept="image/jpeg,image/png" /></Field>
          <label className="check"><input type="checkbox" name="locate" />{' '}{tr('Attach my current location')}</label>
          <label className="check"><input type="checkbox" name="shared" />{' '}{tr('Share with the community')}</label>
          <label className="check"><input type="checkbox" name="sensitive" />{' '}{tr('Sensitive species or nest: hide the location from others')}</label>
        </Form>
      </details>
      <div className="actions">
        <label className="check"><input type="checkbox" checked={mine} onChange={(e) => setMine(e.target.checked)} />{' '}{tr('Only mine')}</label>
        <select aria-label={tr('Group')} value={group} onChange={(e) => setGroup(e.target.value)}><option value="">{tr('All groups')}</option><Options values={GROUPS} /></select>
      </div>
      <Sightings />
      <MapView pins={pins} />
      <State data={data} error={error}>{() => data!.length ? <div className="cards">{data!.map((o) => (
        <article key={o.id} className="card">
          {o.hasPhoto && <ObservationPhoto id={o.id} />}
          <h3>{o.name ?? `Unidentified ${label(o.taxonGroup).toLowerCase()}`}</h3>
          <small>{o.observer} · {date(o.observedAt)}{o.habitat && ` · ${o.habitat}`}{o.mine && !o.shared && ' · private'}</small>
          {o.notes && <p>{o.notes}</p>}
          {o.communityName && <small>{tr('Community suggests')}{' '}<b>{o.communityName}</b> ({o.agreeing}{tr('). Not expert verified.')}</small>}
          {o.verifiedName && <small>{tr('Verified by')} {o.verifiedBy}: <b>{o.verifiedName}</b></small>}
          {o.locationProtected && <small className="advice">{tr('Location protected')}</small>}
          <div className="actions">
            <ObservationTools id={o.id} mine={o.mine} hasPhoto={o.hasPhoto} onChange={reload} />
            <button className="ghost" onClick={() => { const name = prompt('What do you think it is?', o.communityName ?? o.name ?? ''); if (name?.trim()) api(`/observations/${o.id}/identification`, 'PUT', { name }).then(reload).catch((e: Error) => alert(e.message)); }}>{tr('Suggest ID')}</button>
            {o.mine ? <button className="link" onClick={() => { if (confirm('Delete this observation?')) api(`/observations/${o.id}`, 'DELETE').then(refresh); }}>{tr('Delete')}</button>
              : <button className="link" onClick={() => report('OBSERVATION', o.id)}>{tr('Report')}</button>}
          </div>
        </article>
      ))}</div> : <Empty title={tr('No observations yet')} />}</State>
      <CitizenScience />
      <section><h2>{tr('My checklist')}</h2>
        {checklist.data?.length ? <ul className="list">{checklist.data.map((c) => <li key={c.name + c.taxonGroup}><strong>{c.name}</strong><small>{label(c.taxonGroup)} · {c.sightings}</small></li>)}</ul> : <p className="muted">{tr('Named observations appear here.')}</p>}
      </section>
      <section><h2>{tr('My sightings by month')}</h2>
        {trends.data?.length ? <table><tbody>{trends.data.map((t) => <tr key={t.month}><td>{new Date(2000, t.month - 1).toLocaleString(undefined, { month: 'short' })}</td>
          <td><span className="bar" style={{ width: `${(t.count / most) * 100}%` }} /></td><td>{t.count}</td></tr>)}</tbody></table> : <p className="muted">{tr('No data yet.')}</p>}
      </section>
    </>
  );
}
