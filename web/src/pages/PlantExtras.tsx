import { volumeShown, volumeStored, volumeUnit, weightStored, weightUnit } from '../units';
import QRCode from 'qrcode';
import { useEffect, useState } from 'react';
import { api, fetchBlob } from '../api';
import { prepareImage } from '../image';
import type { Passport, Species } from '../types';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t } from '../i18n';

function Photo({ id, caption, takenOn, onDelete }: { id: string; caption: string | null; takenOn: string; onDelete: () => void }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    let made = '';
    let live = true;
    fetchBlob(`/photos/${id}/content`).then((b) => { if (live) { made = URL.createObjectURL(b); setUrl(made); } }).catch(() => {});
    return () => { live = false; if (made) URL.revokeObjectURL(made); };
  }, [id]);
  return (
    <figure className="card">
      {url && <img src={url} alt={caption ?? `Plant on ${takenOn}`} />}
      <figcaption>{date(takenOn)} {caption}</figcaption>
      <button className="link" onClick={onDelete}>{t('Delete')}</button>
    </figure>
  );
}

export function Photos({ plantId }: { plantId: string }) {
  const { data, error, reload } = useLoad(() => api<{ id: string; caption: string | null; takenOn: string }[]>(`/plants/${plantId}/photos`), [plantId]);
  const [message, setMessage] = useState('');
  async function add(file?: File) {
    if (!file) return;
    setMessage('Uploading…');
    try {
      await api(`/plants/${plantId}/photos`, 'POST', await prepareImage(file));
      setMessage('');
      reload();
    } catch (e) {
      setMessage((e as Error).message);
    }
  }
  return (
    <section><h2>{t('Photo timeline')}</h2>
      <State data={data} error={error}>{() => data!.length ? (
        <div className="cards">{data!.map((p) => <Photo key={p.id} {...p} onDelete={async () => {
          if (confirm('Delete this photo?')) { await api(`/photos/${p.id}`, 'DELETE'); reload(); }
        }} />)}</div>
      ) : <Empty title={t('No photos yet')} />}</State>
      <Field label={t('Add a photo')}><input type="file" accept="image/jpeg,image/png" onChange={(e) => { add(e.target.files?.[0]); e.target.value = ''; }} /></Field>
      {message && <p role="status">{message}</p>}
    </section>
  );
}

const SYMPTOMS = ['YELLOW_LEAVES', 'BROWN_TIPS', 'WILTING', 'SPOTS', 'WHITE_POWDER', 'STICKY_RESIDUE', 'HOLES', 'LEGGY', 'ROOT_SMELL', 'LEAF_DROP', 'SCORCHED_PATCHES', 'STUNTED'];
interface Assessment { causes: { name: string; confidence: string; checks: string[]; actions: string[]; prevention: string }[]; disclaimer: string }

export function Health({ plantId }: { plantId: string }) {
  const past = useLoad(() => api<{ id: string; result: string; createdAt: string; outcome: string | null }[]>(`/plants/${plantId}/health`), [plantId]);
  const [picked, setPicked] = useState<string[]>([]);
  const [result, setResult] = useState<Assessment>();
  return (
    <section><h2>{t('Plant health')}</h2>
      <details><summary>{t('Something looks wrong')}</summary>
        <Form submit="Check possible causes" reset={false} onSubmit={async (v) => {
          if (!picked.length) throw new Error('Pick at least one symptom');
          setResult(await api<Assessment>(`/plants/${plantId}/health`, 'POST', { symptoms: picked, soil: v.soil || null, followUp: v.followUp === 'on' }));
          past.reload();
        }}>
          <fieldset className="grid2"><legend>{t('What do you see?')}</legend>
            {SYMPTOMS.map((s) => <label key={s} className="check"><input type="checkbox" checked={picked.includes(s)}
              onChange={(e) => setPicked(e.target.checked ? [...picked, s] : picked.filter((x) => x !== s))} /> {label(s)}</label>)}
          </fieldset>
          <Field label={t('Soil right now')}><select name="soil"><option value="">{t('Not checked')}</option><Options values={['DRY', 'OK', 'WET']} /></select></Field>
          <label className="check"><input type="checkbox" name="followUp" defaultChecked />{' '}{t('Remind me to check again in 5 days')}</label>
        </Form>
        {result && (
          <div>
            {result.causes.length === 0 && <p>{t('No likely cause matched these symptoms.')}</p>}
            {result.causes.map((c) => (
              <article key={c.name} className="card">
                <h3>{c.name}</h3><small>{label(c.confidence)}{' '}{t('confidence')}</small>
                <p><b>{t('Check:')}</b> {c.checks.join(' ')}</p>
                <ul>{c.actions.map((a) => <li key={a}>{a}</li>)}</ul>
                <small>{t('Prevention:')}{' '}{c.prevention}</small>
              </article>
            ))}
            <p className="muted">{result.disclaimer}</p>
          </div>
        )}
      </details>
      {past.data && past.data.length > 0 && <ul className="list">{past.data.map((a) => <li key={a.id}><small>{date(a.createdAt)}: {a.result}</small>
        <select aria-label={t('How did it go?')} value={a.outcome ?? ''} onChange={(e) => e.target.value && api(`/plants/${plantId}/health/${a.id}/outcome`, 'PUT', { outcome: e.target.value }).then(past.reload).catch((x: Error) => alert(x.message))}>
          <option value="">{t('How did it go?')}</option><Options values={['RECOVERED', 'BETTER', 'SAME', 'WORSE', 'LOST']} />
        </select></li>)}</ul>}
      <Advice plantId={plantId} />
    </section>
  );
}

interface Reading { observations: string; possibleProblems: string[]; nextSteps: string[]; disclaimer: string }

/** Photo reading by the AI service, and questions to human experts. */
function Advice({ plantId }: { plantId: string }) {
  const asked = useLoad(() => api<{ id: string; question: string; answer: string | null; expert: string | null; expertField: string | null }[]>(`/plants/${plantId}/health/consultations`), [plantId]);
  const [reading, setReading] = useState<Reading>();
  const [message, setMessage] = useState('');
  async function read(file?: File) {
    if (!file) return;
    setMessage('Looking at the photo…');
    try {
      setReading(await api<Reading>(`/plants/${plantId}/health/photo`, 'POST', await prepareImage(file)));
      setMessage('');
    } catch (e) {
      setMessage((e as Error).message);
    }
  }
  return (
    <>
      <details><summary>{t('Ask about a photo (AI)')}</summary>
        <Field label={t('Photo of the problem')}><input type="file" accept="image/*" onChange={(e) => read(e.target.files?.[0])} /></Field>
        {message && <p role="status">{message}</p>}
        {reading && <div><p>{reading.observations}</p><ul>{[...reading.possibleProblems, ...reading.nextSteps].map((x) => <li key={x}>{x}</li>)}</ul><p className="muted">{reading.disclaimer}</p></div>}
      </details>
      <details><summary>{t('Ask an expert')}</summary>
        {asked.data?.map((c) => <div key={c.id} className="card"><p>{c.question}</p>{c.answer ? <p><strong>{c.expert} ({c.expertField}):</strong> {c.answer}</p> : <p className="muted">{t('Waiting for an answer.')}</p>}</div>)}
        <Form submit={t('Send question')} onSubmit={async (v) => { await api(`/plants/${plantId}/health/consultations`, 'POST', v); asked.reload(); }}>
          <Field label={t('Your question')}><textarea name="question" required maxLength={2000} /></Field>
        </Form>
      </details>
    </>
  );
}

export function Harvest({ plantId }: { plantId: string }) {
  const [saved, setSaved] = useState(false);
  return (
    <details><summary>{t('Record a harvest')}</summary>
      <Form submit="Save harvest" onSubmit={async (v) => {
        await api(`/plants/${plantId}/harvests`, 'POST', { harvestedOn: v.harvestedOn, weightGrams: weightStored(num(v.weightGrams)), estimatedValue: num(v.estimatedValue) });
        setSaved(true);
      }}>
        <div className="grid2">
          <Field label={t('Date')}><input name="harvestedOn" type="date" defaultValue={today()} required /></Field>
          <Field label={`${t('Weight')} (${weightUnit()})`}><input name="weightGrams" type="number" min="0.1" step="0.1" required /></Field>
          <Field label={t('Estimated value')}><input name="estimatedValue" type="number" min="0" step="0.01" /></Field>
        </div>
      </Form>
      {saved && <p role="status">{t('Harvest saved. See it on the garden page.')}</p>}
    </details>
  );
}

export function Qr({ plantId }: { plantId: string }) {
  const [src, setSrc] = useState('');
  return (
    <section><h2>{t('Plant label')}</h2>
      {src ? <><img src={src} alt={t('QR code for this plant')} width="200" height="200" /><p><a href={src} download="plant-qr.png">{t('Download')}</a></p></>
        : <button className="ghost" onClick={async () => setSrc(await QRCode.toDataURL(`${location.origin}/plants/${plantId}`, { margin: 2, width: 400 }))}>{t('Show QR code')}</button>}
      <small>{t('Only people with access to this garden can open the plant after signing in.')}</small>
    </section>
  );
}

export function EditPlant({ passport, onSaved }: { passport: Passport; onSaved: () => void }) {
  const p = passport.plant;
  const species = useLoad(() => api<Species[]>('/species'));
  return (
    <details><summary>{t('Edit details')}</summary>
      {species.data && <Form submit="Save changes" reset={false} onSubmit={async (v) => {
        await api(`/plants/${p.id}`, 'PUT', {
          nickname: v.nickname, speciesId: v.speciesId || null, status: v.status, acquiredOn: v.acquiredOn || null,
          plantedOn: v.plantedOn || null, purchaseCost: num(v.purchaseCost), sourceNursery: text(v.sourceNursery),
          locationNote: text(v.locationNote), containerLitres: volumeStored(num(v.containerLitres)), soilMix: text(v.soilMix), notes: text(v.notes),
        });
        onSaved();
      }}>
        <div className="grid2">
          <Field label={t('Nickname')}><input name="nickname" defaultValue={p.nickname} required /></Field>
          <Field label={t('Species')}><select name="speciesId" defaultValue={p.speciesId ?? ''}><option value="">{t('Not sure')}</option>{species.data.map((s) => <option key={s.id} value={s.id}>{s.commonName}</option>)}</select></Field>
          <Field label={t('Status')}><select name="status" defaultValue={p.status}><Options values={['ACTIVE', 'HARVESTED', 'LOST', 'GIVEN_AWAY']} /></select></Field>
          <Field label={t('Acquired')}><input name="acquiredOn" type="date" defaultValue={p.acquiredOn ?? ''} /></Field>
          <Field label={t('Planted')}><input name="plantedOn" type="date" defaultValue={p.plantedOn ?? ''} /></Field>
          <Field label={t('Cost')}><input name="purchaseCost" type="number" min="0" step="0.01" defaultValue={p.purchaseCost ?? ''} /></Field>
          <Field label={`${t('Pot size')} (${volumeUnit()})`}><input name="containerLitres" type="number" min="0.1" step="0.1" defaultValue={volumeShown(p.containerLitres)} /></Field>
          <Field label={t('Nursery')}><input name="sourceNursery" defaultValue={p.sourceNursery ?? ''} /></Field>
          <Field label={t('Location')}><input name="locationNote" defaultValue={p.locationNote ?? ''} /></Field>
          <Field label={t('Soil mix')}><input name="soilMix" defaultValue={p.soilMix ?? ''} /></Field>
        </div>
        <Field label={t('Notes')}><textarea name="notes" defaultValue={p.notes ?? ''} /></Field>
      </Form>}
    </details>
  );
}
