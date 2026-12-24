import { useEffect, useState } from 'react';
import { api, fetchBlob } from '../api';
import { prepareImage } from '../image';
import { Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t } from '../i18n';
import { rain, temp, weight } from '../units';

const fail = (e: Error) => alert(e.message);
const LIGHT = ['LOW', 'PARTIAL', 'FULL'];

interface Forecast { days: { date: string; maxC: number | null; rainMm: number | null }[] }

export function GardenConditions({ gardenId }: { gardenId: string }) {
  const score = useLoad(() => api<{ score: number | null; factors: { label: string; points: number }[] }>(`/gardens/${gardenId}/health-score`), [gardenId]);
  const weather = useLoad(() => api<{ status: string; forecast: Forecast | null; alerts: { type: string; date: string; message: string }[]; attribution: string | null }>(`/gardens/${gardenId}/weather`), [gardenId]);
  const windows = useLoad(() => api<{ basis: string; species: { speciesId: string; commonName: string }[] }>(`/gardens/${gardenId}/planting-windows`), [gardenId]);
  const w = weather.data;
  return (
    <section>
      <h2>{t('Condition and weather')}</h2>
      {score.data?.score != null && <p><strong>{t('Health score:')} {score.data.score}/100</strong>{score.data.factors.map((f) => <small key={f.label} className="muted"> · {f.label} ({f.points})</small>)}</p>}
      {w?.alerts.map((a) => <p key={a.type + a.date} className="banner warn">{date(a.date)}: {a.message}</p>)}
      {w?.forecast && <p className="muted">{w.forecast.days.slice(0, 5).map((d) => `${date(d.date)} ${d.maxC != null ? temp(d.maxC) : ''} ${d.rainMm != null ? rain(d.rainMm) : ''}`).join(' · ')}<br /><small>{w.attribution}</small></p>}
      {w?.status === 'NO_LOCATION' && <p className="muted">{t('Set this garden’s location to see its weather.')}</p>}
      {windows.data && <details><summary>{t('What can be planted now')}</summary>
        <p className="muted">{windows.data.basis}</p>
        <p>{windows.data.species.map((s) => s.commonName).join(', ') || t('Nothing in the catalogue matches this month.')}</p>
      </details>}
    </section>
  );
}

function Picture({ gardenId, id, caption, takenOn, onDelete }: { gardenId: string; id: string; caption: string | null; takenOn: string; onDelete?: () => void }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    let made = '';
    let live = true;
    fetchBlob(`/gardens/${gardenId}/photos/${id}/content`).then((b) => { if (live) { made = URL.createObjectURL(b); setUrl(made); } }).catch(() => {});
    return () => { live = false; if (made) URL.revokeObjectURL(made); };
  }, [gardenId, id]);
  return (
    <figure className="card">
      {url && <img src={url} alt={caption ?? `Garden on ${takenOn}`} />}
      <figcaption>{date(takenOn)} {caption}</figcaption>
      {onDelete && <button className="link" onClick={onDelete}>{t('Delete')}</button>}
    </figure>
  );
}

interface Zone { id: string; name: string; sunlight: string; sunHours: number | null; note: string | null }
interface Kit { id: string; name: string; quantity: number; note: string | null }

export function GardenInventory({ gardenId, canEdit }: { gardenId: string; canEdit: boolean }) {
  const base = `/gardens/${gardenId}`;
  const photos = useLoad(() => api<{ id: string; caption: string | null; takenOn: string }[]>(`${base}/photos`), [gardenId]);
  const zones = useLoad(() => api<Zone[]>(`${base}/zones`), [gardenId]);
  const kit = useLoad(() => api<Kit[]>(`${base}/equipment`), [gardenId]);
  const [message, setMessage] = useState('');
  const remove = (path: string, then: () => void) => api(`${base}/${path}`, 'DELETE').then(then).catch(fail);
  async function upload(files: FileList | null) {
    try {
      for (const file of Array.from(files ?? [])) {
        setMessage('Uploading…');
        await api(`${base}/photos`, 'POST', await prepareImage(file));
      }
      setMessage('');
    } catch (e) {
      setMessage((e as Error).message);
    }
    photos.reload();
  }
  return (
    <section>
      <h2>{t('Photos, light and equipment')}</h2>
      <div className="cards">{photos.data?.map((p) => <Picture key={p.id} gardenId={gardenId} {...p} onDelete={canEdit ? () => remove(`photos/${p.id}`, photos.reload) : undefined} />)}</div>
      {canEdit && <Field label={t('Add photos of this space')}><input type="file" accept="image/*" multiple onChange={(e) => upload(e.target.files)} /></Field>}
      {message && <p role="status">{message}</p>}
      <h3>{t('Sunlight zones')}</h3>
      <ul className="list">{zones.data?.map((z) => <li key={z.id}><div><strong>{z.name}</strong><small>{label(z.sunlight)}{z.sunHours != null ? ` · ${z.sunHours} h` : ''}{z.note ? ` · ${z.note}` : ''}</small></div>
        {canEdit && <button className="ghost" onClick={() => remove(`zones/${z.id}`, zones.reload)}>{t('Remove')}</button>}</li>)}</ul>
      {canEdit && <Form submit={t('Add zone')} onSubmit={async (v) => { await api(`${base}/zones`, 'POST', { name: v.name, sunlight: v.sunlight, sunHours: num(v.sunHours), note: text(v.note) }); zones.reload(); }}>
        <div className="grid2">
          <Field label={t('Zone')}><input name="name" required maxLength={80} /></Field>
          <Field label={t('Sunlight')}><select name="sunlight"><Options values={LIGHT} /></select></Field>
          <Field label={t('Hours of sun')}><input name="sunHours" type="number" min="0" max="16" step="0.5" /></Field>
          <Field label={t('Notes')}><input name="note" maxLength={300} /></Field>
        </div>
      </Form>}
      <h3>{t('Equipment')}</h3>
      <ul className="list">{kit.data?.map((k) => <li key={k.id}><div><strong>{k.name} × {k.quantity}</strong><small>{k.note}</small></div>
        {canEdit && <button className="ghost" onClick={() => remove(`equipment/${k.id}`, kit.reload)}>{t('Remove')}</button>}</li>)}</ul>
      {canEdit && <Form submit={t('Add equipment')} onSubmit={async (v) => { await api(`${base}/equipment`, 'POST', { name: v.name, quantity: Number(v.quantity), note: text(v.note) }); kit.reload(); }}>
        <div className="grid2">
          <Field label={t('Item')}><input name="name" required maxLength={100} /></Field>
          <Field label={t('How many')}><input name="quantity" type="number" min="1" defaultValue={1} required /></Field>
          <Field label={t('Notes')}><input name="note" maxLength={300} /></Field>
        </div>
      </Form>}
    </section>
  );
}

interface Food {
  microgreens: { id: string; crop: string; sownOn: string; harvestedOn: string | null; yieldGrams: number | null }[];
  seeds: { id: string; crop: string; savedOn: string; quantityNote: string | null; germinationPercent: number | null }[];
  beds: { id: string; bed: string; cropFamily: string; crop: string; plantedOn: string }[];
  savings: { currency: string; harvestValue: number; spent: number; net: number }[];
}

export function FoodGrowing({ gardenId, canEdit }: { gardenId: string; canEdit: boolean }) {
  const base = `/gardens/${gardenId}`;
  const food = useLoad(() => api<Food>(`${base}/food`), [gardenId]);
  const [warning, setWarning] = useState('');
  const [plan, setPlan] = useState<{ basis: string; lines: { crop: string; plants: number; note: string }[] }>();
  const post = async (path: string, body: unknown) => { await api(`${base}/${path}`, 'POST', body); food.reload(); };
  return (
    <section>
      <h2>{t('Food growing')}</h2>
      <State data={food.data} error={food.error}>{() => {
        const f = food.data!;
        return (
          <>
            {f.savings.map((s) => <p key={s.currency}>{t('Harvest value less costs:')} {s.currency} {s.net.toFixed(2)} <small className="muted">({s.harvestValue.toFixed(2)} − {s.spent.toFixed(2)})</small></p>)}
            <details><summary>{t('Microgreens')}</summary>
              <ul className="list">{f.microgreens.map((m) => <li key={m.id}><div><strong>{m.crop}</strong><small>{t('Sown')} {date(m.sownOn)}{m.harvestedOn ? ` · ${date(m.harvestedOn)} · ${weight(m.yieldGrams ?? 0)}` : ''}</small></div>
                {canEdit && !m.harvestedOn && <Form submit={t('Harvested')} onSubmit={(v) => post(`microgreens/${m.id}/harvest`, { harvestedOn: today(), yieldGrams: Number(v.yieldGrams) })}>
                  <Field label={t('Weight (grams)')}><input name="yieldGrams" type="number" min="0" required /></Field></Form>}</li>)}</ul>
              {canEdit && <Form submit={t('Sow a tray')} onSubmit={(v) => post('microgreens', v)}>
                <div className="grid2"><Field label={t('Crop')}><input name="crop" required maxLength={60} /></Field><Field label={t('Date')}><input name="sownOn" type="date" defaultValue={today()} required /></Field></div>
              </Form>}
            </details>
            <details><summary>{t('Saved seeds')}</summary>
              <ul className="list">{f.seeds.map((s) => <li key={s.id}><small>{s.crop} · {date(s.savedOn)}{s.quantityNote ? ` · ${s.quantityNote}` : ''}{s.germinationPercent != null ? ` · ${s.germinationPercent}%` : ''}</small></li>)}</ul>
              {canEdit && <Form submit={t('Record seeds')} onSubmit={(v) => post('seeds', { crop: v.crop, savedOn: v.savedOn, quantityNote: text(v.quantityNote), germinationPercent: num(v.germinationPercent) })}>
                <div className="grid2">
                  <Field label={t('Crop')}><input name="crop" required maxLength={60} /></Field>
                  <Field label={t('Date')}><input name="savedOn" type="date" defaultValue={today()} required /></Field>
                  <Field label={t('How much')}><input name="quantityNote" maxLength={200} /></Field>
                  <Field label={t('Germination test (%)')}><input name="germinationPercent" type="number" min="0" max="100" /></Field>
                </div>
              </Form>}
            </details>
            <details><summary>{t('Crop rotation')}</summary>
              <ul className="list">{f.beds.map((b) => <li key={b.id}><small>{b.bed}: {b.crop} ({b.cropFamily}) · {date(b.plantedOn)}</small></li>)}</ul>
              {warning && <p className="banner warn">{warning}</p>}
              {canEdit && <Form submit={t('Record planting')} onSubmit={async (v) => { setWarning((await api<{ warning: string | null }>(`${base}/beds`, 'POST', v)).warning ?? ''); food.reload(); }}>
                <div className="grid2">
                  <Field label={t('Bed or pot')}><input name="bed" required maxLength={60} /></Field>
                  <Field label={t('Crop')}><input name="crop" required maxLength={60} /></Field>
                  <Field label={t('Plant family')}><input name="cropFamily" required maxLength={60} /></Field>
                  <Field label={t('Date')}><input name="plantedOn" type="date" defaultValue={today()} required /></Field>
                </div>
              </Form>}
            </details>
            <details><summary>{t('Plan for a family')}</summary>
              <Form submit={t('Show plan')} reset={false} onSubmit={async (v) => setPlan(await api(`/food-plan?people=${Number(v.people)}`))}>
                <Field label={t('People to feed')}><input name="people" type="number" min="1" max="20" defaultValue={2} required /></Field>
              </Form>
              {plan && <><p className="muted">{plan.basis}</p><ul>{plan.lines.map((l) => <li key={l.crop}>{l.crop}: {l.plants} · {l.note}</li>)}</ul></>}
            </details>
          </>
        );
      }}</State>
    </section>
  );
}

export const STAGES = ['SEEDLING', 'YOUNG', 'MATURE', 'DORMANT'];

export function GrowthStage({ plantId }: { plantId: string }) {
  const s = useLoad(() => api<{ stage: string }>(`/plants/${plantId}/growth-stage`), [plantId]);
  if (!s.data) return null;
  return (
    <Field label={t('Growth stage (changes the next care dates)')}><select value={s.data.stage} onChange={(e) => api(`/plants/${plantId}/growth-stage`, 'PUT', { stage: e.target.value || null }).then(s.reload).catch(fail)}>
      <option value="">{t('Not set')}</option><Options values={STAGES} />
    </select></Field>
  );
}
