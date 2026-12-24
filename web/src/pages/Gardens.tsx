import { Guides } from './Guides';
import { GardenGoals } from './Social';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useState } from 'react';
import { api } from '../api';
import type { Garden, Plant, Species } from '../types';
import { Empty, Field, Form, Options, State, label, num, text, useLoad } from '../ui';
import { GrowingSection } from './Growing';
import { SensorsSection } from './Sensors';
import { t } from '../i18n';
import { area, areaShown, areaStored, areaUnit, volumeStored, volumeUnit } from '../units';
import { FoodGrowing, GardenConditions, GardenInventory } from './GardenTools';

const TYPES = ['BALCONY', 'INDOOR', 'TERRACE', 'KITCHEN', 'FLOWER', 'HERBAL', 'FRUIT', 'VEGETABLE', 'VERTICAL', 'HYDROPONIC', 'AQUAPONIC', 'COMMUNITY', 'SCHOOL', 'FARM', 'RESTORATION', 'ROOFTOP', 'MICROGREENS', 'POLLINATOR', 'NATIVE', 'BONSAI', 'TERRARIUM'];
const SOILS = ['SANDY', 'LOAMY', 'CLAY', 'POTTING_MIX'];

export function GardensPage() {
  const { data, error, reload } = useLoad(() => api<Garden[]>('/gardens'));
  const nav = useNavigate();
  return (
    <>
      <h1>{t('My Garden')}</h1>
      <State data={data} error={error}>{() => data!.length ? (
        <div className="cards">{data!.map((g) => (
          <Link key={g.id} to={`/gardens/${g.id}`} className="card">
            <h3>{g.name}</h3><p>{label(g.gardenType)} · {label(g.sunlight)}{' '}{t('sun')}</p>
            <small>{g.plantCount}{' '}{t('plant(s) ·')}{' '}{label(g.role)}</small>
          </Link>
        ))}</div>
      ) : <Empty title={t('No gardens yet')}><p>{t('A single windowsill counts.')}</p></Empty>}</State>
      <details><summary>{t('New garden')}</summary>
        <Form submit="Create garden" onSubmit={async (v) => {
          const g = await api<Garden>('/gardens', 'POST', {
            name: v.name, gardenType: v.gardenType, sunlight: v.sunlight, areaSqm: areaStored(num(v.areaSqm)), soilType: v.soilType || null,
            description: text(v.description), soilInfo: text(v.soilInfo), waterSource: text(v.waterSource),
          });
          nav(`/gardens/${g.id}`);
        }}>
          <Field label={t('Name')}><input name="name" required maxLength={100} /></Field>
          <div className="grid2">
            <Field label={t('Type')}><select name="gardenType"><Options values={TYPES} /></select></Field>
            <Field label={t('Sunlight')}><select name="sunlight" defaultValue="PARTIAL"><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
            <Field label={`${t('Area')} (${areaUnit()})`}><input name="areaSqm" type="number" min="0" step="0.5" /></Field>
            <Field label={t('Water source')}><input name="waterSource" /></Field>
          </div>
          <Field label={t('Soil type')}><select name="soilType"><option value="">{t('Not set')}</option><Options values={SOILS} /></select></Field>
          <Field label={t('Soil')}><input name="soilInfo" /></Field>
          <Field label={t('Description')}><textarea name="description" /></Field>
        </Form>
      </details>
      <details><summary>{t('Join a shared garden')}</summary>
        <Form submit="Join" onSubmit={async (v) => { await api('/gardens/invitations/accept', 'POST', v); reload(); }}>
          <Field label={t('Invitation code')}><input name="code" required /></Field>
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
        <p className="muted">{label(g!.gardenType)} · {label(g!.sunlight)}{' '}{t('sun')}{g!.areaSqm ? ` · ${area(g!.areaSqm)}` : ''}</p>
        {g!.description && <p>{g!.description}</p>}
        {canEdit && (
          <details><summary>{t('Edit garden')}</summary>
            <Form submit="Save changes" reset={false} onSubmit={async (v) => {
              await api(`/gardens/${id}`, 'PUT', {
                name: v.name, gardenType: v.gardenType, sunlight: v.sunlight, areaSqm: areaStored(num(v.areaSqm)), soilType: v.soilType || null, description: text(v.description),
                soilInfo: text(v.soilInfo), waterSource: text(v.waterSource), locationName: g!.locationName, latitude: g!.latitude, longitude: g!.longitude,
              });
              garden.reload();
            }}>
              <Field label={t('Name')}><input name="name" defaultValue={g!.name} required /></Field>
              <div className="grid2">
                <Field label={t('Type')}><select name="gardenType" defaultValue={g!.gardenType}><Options values={TYPES} /></select></Field>
                <Field label={t('Sunlight')}><select name="sunlight" defaultValue={g!.sunlight}><Options values={['LOW', 'PARTIAL', 'FULL']} /></select></Field>
                <Field label={`${t('Area')} (${areaUnit()})`}><input name="areaSqm" type="number" min="0" step="0.5" defaultValue={areaShown(g!.areaSqm)} /></Field>
                <Field label={t('Water source')}><input name="waterSource" defaultValue={g!.waterSource ?? ''} /></Field>
              </div>
              <Field label={t('Soil type')}><select name="soilType" defaultValue={g!.soilType ?? ''}><option value="">{t('Not set')}</option><Options values={SOILS} /></select></Field>
              <Field label={t('Soil')}><input name="soilInfo" defaultValue={g!.soilInfo ?? ''} /></Field>
              <Field label={t('Description')}><textarea name="description" defaultValue={g!.description ?? ''} /></Field>
            </Form>
          </details>
        )}
        {canEdit && <button type="button" className="ghost" onClick={() => navigator.geolocation.getCurrentPosition(async (p) => {
          await api(`/gardens/${id}`, 'PUT', { name: g!.name, gardenType: g!.gardenType, sunlight: g!.sunlight, areaSqm: g!.areaSqm, description: g!.description,
            soilInfo: g!.soilInfo, soilType: g!.soilType, waterSource: g!.waterSource, locationName: g!.locationName,
            latitude: Math.round(p.coords.latitude * 100) / 100, longitude: Math.round(p.coords.longitude * 100) / 100 });
          window.location.reload();
        }, () => alert('Location was not shared'))}>{t('Use my location for this garden')}</button>}
        <GardenConditions gardenId={g!.id} />
        <section>
          <h2>{t('Plants')}</h2>
          <State data={plants.data} error={plants.error}>{() => plants.data!.length ? (
            <div className="cards">{plants.data!.map((p) => (
              <Link key={p.id} to={`/plants/${p.id}`} className="card">
                <h3>{p.nickname}</h3><p>{p.commonName ?? 'Species not set'}</p><small>{label(p.status)}</small>
              </Link>
            ))}</div>
          ) : <Empty title={t('No plants yet')} />}</State>
          {canEdit && (
            <details><summary>{t('Add a plant')}</summary>
              <Form submit="Add plant" onSubmit={async (v) => {
                await api(`/gardens/${id}/plants`, 'POST', {
                  nickname: v.nickname, speciesId: v.speciesId || null, plantedOn: v.plantedOn || null,
                  containerLitres: volumeStored(num(v.containerLitres)), purchaseCost: num(v.purchaseCost),
                  sourceNursery: text(v.sourceNursery), status: 'ACTIVE',
                });
                plants.reload();
              }}>
                <Field label={t('Nickname')}><input name="nickname" required maxLength={100} /></Field>
                <Field label={t('Species')}><select name="speciesId"><option value="">{t('Not sure')}</option>
                  {species.data?.map((s) => <option key={s.id} value={s.id}>{s.commonName} ({s.scientificName})</option>)}</select></Field>
                <div className="grid2">
                  <Field label={t('Planted on')}><input name="plantedOn" type="date" /></Field>
                  <Field label={`${t('Pot size')} (${volumeUnit()})`}><input name="containerLitres" type="number" min="0.1" step="0.1" /></Field>
                  <Field label={t('Cost')}><input name="purchaseCost" type="number" min="0" step="0.01" /></Field>
                  <Field label={t('Nursery')}><input name="sourceNursery" /></Field>
                </div>
              </Form>
            </details>
          )}
        </section>
        <p><Link to={`/gardens/${g!.id}/designer`}>{t('Design this garden (plan and 3D view) →')}</Link></p>
        <GrowingSection gardenId={g!.id} canEdit={!!canEdit} />
        <GardenGoals gardenId={g!.id} canEdit={!!canEdit} />
        <Guides />
        <FoodGrowing gardenId={g!.id} canEdit={!!canEdit} />
        <GardenInventory gardenId={g!.id} canEdit={!!canEdit} />
        <SensorsSection gardenId={g!.id} owner={g!.role === 'OWNER'} />
        <section>
          <h2>{t('People')}</h2>
          <ul className="list">{members.data?.map((m) => <li key={m.userId}><div><strong>{m.displayName}</strong><small>{label(m.role)}</small></div>
            {g!.role === 'OWNER' && m.role !== 'OWNER' && <button className="ghost" onClick={async () => { if (confirm(`Remove ${m.displayName}?`)) { await api(`/gardens/${id}/members/${m.userId}`, 'DELETE'); members.reload(); } }}>{t('Remove')}</button>}</li>)}</ul>
          {g!.role === 'OWNER' && (
            <>
              <details><summary>{t('Invite someone')}</summary>
                <Form submit="Create invitation" onSubmit={async (v) => setCode((await api<{ code: string }>(`/gardens/${id}/invitations`, 'POST', v)).code)}>
                  <Field label={t('Their email')}><input name="email" type="email" required /></Field>
                  <Field label={t('Access')}><select name="role"><Options values={['EDITOR', 'VIEWER']} /></select></Field>
                </Form>
                {code && <p className="banner">{t('Send them this code (valid 7 days):')}{' '}<code>{code}</code></p>}
              </details>
              <button className="danger" onClick={async () => {
                if (confirm(`Delete "${g!.name}" and all its plants? This cannot be undone.`)) { await api(`/gardens/${id}`, 'DELETE'); nav('/gardens'); }
              }}>{t('Delete garden')}</button>
            </>
          )}
        </section>
      </>
    )}</State>
  );
}
