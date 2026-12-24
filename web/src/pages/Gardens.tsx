import { Link, useNavigate, useParams } from 'react-router-dom';
import { useState } from 'react';
import { api } from '../api';
import type { Garden, Plant, Species } from '../types';
import { Empty, Field, Form, Options, State, label, num, text, useLoad } from '../ui';
import { GrowingSection } from './Growing';
import { SensorsSection } from './Sensors';

const TYPES = ['BALCONY', 'INDOOR', 'TERRACE', 'KITCHEN', 'FLOWER', 'HERBAL', 'FRUIT', 'VEGETABLE', 'VERTICAL', 'HYDROPONIC', 'AQUAPONIC', 'COMMUNITY', 'SCHOOL', 'FARM', 'RESTORATION'];

export function GardensPage() {
  const { data, error, reload } = useLoad(() => api<Garden[]>('/gardens'));
  const nav = useNavigate();
  return (
    <>
      <h1>My Garden</h1>
      <State data={data} error={error}>{() => data!.length ? (
        <div className="cards">{data!.map((g) => (
          <Link key={g.id} to={`/gardens/${g.id}`} className="card">
            <h3>{g.name}</h3><p>{label(g.gardenType)} · {label(g.sunlight)} sun</p>
            <small>{g.plantCount} plant(s) · {label(g.role)}</small>
          </Link>
        ))}</div>
      ) : <Empty title="No gardens yet"><p>A single windowsill counts.</p></Empty>}</State>
      <details><summary>New garden</summary>
        <Form submit="Create garden" onSubmit={async (v) => {
          const g = await api<Garden>('/gardens', 'POST', {
            name: v.name, gardenType: v.gardenType, sunlight: v.sunlight, areaSqm: num(v.areaSqm),
            description: text(v.description), soilInfo: text(v.soilInfo), waterSource: text(v.waterSource),
          });
          nav(`/gardens/${g.id}`);
        }}>
          <Field label="Name"><input name="name" required maxLength={100} /></Field>
          <div className="grid2">
            <Field label="Type"><select name="gardenType"><Options values={TYPES} /></select></Field>
            <Field label="Sunlight"><select name="sunlight" defaultValue="PARTIAL"><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
            <Field label="Area (m²)"><input name="areaSqm" type="number" min="0" step="0.5" /></Field>
            <Field label="Water source"><input name="waterSource" /></Field>
          </div>
          <Field label="Soil"><input name="soilInfo" /></Field>
          <Field label="Description"><textarea name="description" /></Field>
        </Form>
      </details>
      <details><summary>Join a shared garden</summary>
        <Form submit="Join" onSubmit={async (v) => { await api('/gardens/invitations/accept', 'POST', v); reload(); }}>
          <Field label="Invitation code"><input name="code" required /></Field>
        </Form>
      </details>
    </>
  );
}

export function GardenPage() {
  const { id } = useParams();
  const nav = useNavigate();
  const garden = useLoad(() => api<Garden>(`/gardens/${id}`), [id]);
  const plants = useLoad(() => api<Plant[]>(`/gardens/${id}/plants`), [id]);
  const species = useLoad(() => api<Species[]>('/species'));
  const members = useLoad(() => api<{ userId: string; displayName: string; role: string }[]>(`/gardens/${id}/members`), [id]);
  const [code, setCode] = useState('');
  const g = garden.data;
  const canEdit = g && g.role !== 'VIEWER';
  return (
    <State data={g} error={garden.error}>{() => (
      <>
        <h1>{g!.name}</h1>
        <p className="muted">{label(g!.gardenType)} · {label(g!.sunlight)} sun{g!.areaSqm ? ` · ${g!.areaSqm} m²` : ''}</p>
        {g!.description && <p>{g!.description}</p>}
        {canEdit && (
          <details><summary>Edit garden</summary>
            <Form submit="Save changes" reset={false} onSubmit={async (v) => {
              await api(`/gardens/${id}`, 'PUT', {
                name: v.name, gardenType: v.gardenType, sunlight: v.sunlight, areaSqm: num(v.areaSqm), description: text(v.description),
                soilInfo: text(v.soilInfo), waterSource: text(v.waterSource), locationName: g!.locationName, latitude: g!.latitude, longitude: g!.longitude,
              });
              garden.reload();
            }}>
              <Field label="Name"><input name="name" defaultValue={g!.name} required /></Field>
              <div className="grid2">
                <Field label="Type"><select name="gardenType" defaultValue={g!.gardenType}><Options values={TYPES} /></select></Field>
                <Field label="Sunlight"><select name="sunlight" defaultValue={g!.sunlight}><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
                <Field label="Area (m²)"><input name="areaSqm" type="number" min="0" step="0.5" defaultValue={g!.areaSqm ?? ''} /></Field>
                <Field label="Water source"><input name="waterSource" defaultValue={g!.waterSource ?? ''} /></Field>
              </div>
              <Field label="Soil"><input name="soilInfo" defaultValue={g!.soilInfo ?? ''} /></Field>
              <Field label="Description"><textarea name="description" defaultValue={g!.description ?? ''} /></Field>
            </Form>
          </details>
        )}
        <section>
          <h2>Plants</h2>
          <State data={plants.data} error={plants.error}>{() => plants.data!.length ? (
            <div className="cards">{plants.data!.map((p) => (
              <Link key={p.id} to={`/plants/${p.id}`} className="card">
                <h3>{p.nickname}</h3><p>{p.commonName ?? 'Species not set'}</p><small>{label(p.status)}</small>
              </Link>
            ))}</div>
          ) : <Empty title="No plants yet" />}</State>
          {canEdit && (
            <details><summary>Add a plant</summary>
              <Form submit="Add plant" onSubmit={async (v) => {
                await api(`/gardens/${id}/plants`, 'POST', {
                  nickname: v.nickname, speciesId: v.speciesId || null, plantedOn: v.plantedOn || null,
                  containerLitres: num(v.containerLitres), purchaseCost: num(v.purchaseCost),
                  sourceNursery: text(v.sourceNursery), status: 'ACTIVE',
                });
                plants.reload();
              }}>
                <Field label="Nickname"><input name="nickname" required maxLength={100} /></Field>
                <Field label="Species"><select name="speciesId"><option value="">Not sure</option>
                  {species.data?.map((s) => <option key={s.id} value={s.id}>{s.commonName} ({s.scientificName})</option>)}</select></Field>
                <div className="grid2">
                  <Field label="Planted on"><input name="plantedOn" type="date" /></Field>
                  <Field label="Pot size (litres)"><input name="containerLitres" type="number" min="0.1" step="0.1" /></Field>
                  <Field label="Cost"><input name="purchaseCost" type="number" min="0" step="0.01" /></Field>
                  <Field label="Nursery"><input name="sourceNursery" /></Field>
                </div>
              </Form>
            </details>
          )}
        </section>
        <p><Link to={`/gardens/${g!.id}/designer`}>Design this garden (plan and 3D view) →</Link></p>
        <GrowingSection gardenId={g!.id} canEdit={!!canEdit} />
        <SensorsSection gardenId={g!.id} owner={g!.role === 'OWNER'} />
        <section>
          <h2>People</h2>
          <ul className="list">{members.data?.map((m) => <li key={m.userId}><div><strong>{m.displayName}</strong><small>{label(m.role)}</small></div>
            {g!.role === 'OWNER' && m.role !== 'OWNER' && <button className="ghost" onClick={async () => { if (confirm(`Remove ${m.displayName}?`)) { await api(`/gardens/${id}/members/${m.userId}`, 'DELETE'); members.reload(); } }}>Remove</button>}</li>)}</ul>
          {g!.role === 'OWNER' && (
            <>
              <details><summary>Invite someone</summary>
                <Form submit="Create invitation" onSubmit={async (v) => setCode((await api<{ code: string }>(`/gardens/${id}/invitations`, 'POST', v)).code)}>
                  <Field label="Their email"><input name="email" type="email" required /></Field>
                  <Field label="Access"><select name="role"><Options values={['EDITOR', 'VIEWER']} /></select></Field>
                </Form>
                {code && <p className="banner">Send them this code (valid 7 days): <code>{code}</code></p>}
              </details>
              <button className="danger" onClick={async () => {
                if (confirm(`Delete "${g!.name}" and all its plants? This cannot be undone.`)) { await api(`/gardens/${id}`, 'DELETE'); nav('/gardens'); }
              }}>Delete garden</button>
            </>
          )}
        </section>
      </>
    )}</State>
  );
}
