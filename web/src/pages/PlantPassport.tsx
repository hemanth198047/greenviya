import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api';
import type { Passport } from '../types';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { EditPlant, Harvest, Health, Photos, Qr } from './PlantExtras';
import { GrowthStage } from './GardenTools';
import { volume } from '../units';
import { t } from '../i18n';

export function PlantPage() {
  const { id } = useParams();
  const nav = useNavigate();
  const { data, error, reload } = useLoad(() => api<Passport>(`/plants/${id}`), [id]);
  return (
    <State data={data} error={error}>{() => {
      const { plant: p, schedules, events, measurements } = data!;
      return (
        <>
          <h1>{p.nickname}</h1>
          <p className="muted">{p.commonName ? <>{p.commonName} · <i>{p.scientificName}</i></> : 'Species not set'} · {p.gardenName}</p>
          {(p.toxicToPets || p.toxicToHumans) && (
            <p className="banner warn">{t('Toxic to')}{' '}{[p.toxicToPets && 'pets', p.toxicToHumans && 'people'].filter(Boolean).join(' and ')}. {p.toxicityNote}</p>
          )}
          <dl className="facts">
            <dt>{t('Plant ID')}</dt><dd><code>{p.id}</code></dd>
            <dt>{t('Planted')}</dt><dd>{p.plantedOn ?? '—'}</dd>
            <dt>{t('Pot')}</dt><dd>{p.containerLitres ? volume(p.containerLitres) : '—'}</dd>
            <dt>{t('Nursery')}</dt><dd>{p.sourceNursery ?? '—'}</dd>
            <dt>{t('Cost')}</dt><dd>{p.purchaseCost ?? '—'}</dd>
          </dl>
          <EditPlant passport={data!} onSaved={reload} />
          <Photos plantId={p.id} />
          <GrowthStage plantId={p.id} />
          <Health plantId={p.id} />
          <Harvest plantId={p.id} />
          <section><h2>{t('Care schedule')}</h2>
            <ul className="list">{schedules.map((s) => <li key={s.id}><strong>{label(s.careType)} · {date(s.nextDue)}</strong><small>{s.reason}</small></li>)}</ul>
          </section>
          <section><h2>{t('History')}</h2>
            {events.length ? <ul className="list">{events.map((e) => <li key={e.id}><strong>{label(e.eventType)}</strong><small>{new Date(e.occurredAt).toLocaleString()} {e.note}</small></li>)}</ul> : <Empty title={t('No care recorded yet')} />}
            <details><summary>{t('Record something')}</summary>
              <Form submit="Save record" onSubmit={async (v) => { await api(`/plants/${id}/events`, 'POST', { eventType: v.eventType, note: text(v.note), clientRef: crypto.randomUUID() }); reload(); }}>
                <Field label={t('What happened')}><select name="eventType"><Options values={['NOTE', 'WATER', 'FERTILIZE', 'REPOT', 'PRUNE', 'DISEASE', 'TREATMENT', 'FLOWERING', 'FRUITING', 'PROPAGATE', 'INSPECT']} /></select></Field>
                <Field label={t('Note')}><textarea name="note" maxLength={1000} /></Field>
              </Form>
            </details>
          </section>
          <section><h2>{t('Growth')}</h2>
            {measurements.length > 0 && <table><thead><tr><th>{t('Date')}</th><th>{t('Height (cm)')}</th><th>{t('Spread (cm)')}</th></tr></thead>
              <tbody>{measurements.map((m) => <tr key={m.id}><td>{m.measuredOn}</td><td>{m.heightCm ?? '—'}</td><td>{m.spreadCm ?? '—'}</td></tr>)}</tbody></table>}
            <details><summary>{t('Add measurement')}</summary>
              <Form submit="Save measurement" onSubmit={async (v) => { await api(`/plants/${id}/measurements`, 'POST', { measuredOn: v.measuredOn, heightCm: num(v.heightCm), spreadCm: num(v.spreadCm) }); reload(); }}>
                <Field label={t('Date')}><input name="measuredOn" type="date" defaultValue={today()} required /></Field>
                <Field label={t('Height (cm)')}><input name="heightCm" type="number" min="0" step="0.1" /></Field>
                <Field label={t('Spread (cm)')}><input name="spreadCm" type="number" min="0" step="0.1" /></Field>
              </Form>
            </details>
          </section>
          <Qr plantId={p.id} />
          <button className="danger" onClick={async () => {
            if (confirm('Delete this plant and its history? This cannot be undone.')) { await api(`/plants/${id}`, 'DELETE'); nav(`/gardens/${p.gardenId}`); }
          }}>{t('Delete plant')}</button>
        </>
      );
    }}</State>
  );
}
