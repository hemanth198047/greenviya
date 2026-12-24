import { DeviceControl } from './Extras';
import { useState } from 'react';
import { api } from '../api';
import { Field, Form, State, num, useLoad } from '../ui';
import { t } from '../i18n';

interface Device { id: string; name: string; minSoilMoisture: number | null; lastSeenAt: string | null; soilMoisture: number | null; temperature: number | null; light: number | null; simulated: boolean }

function Chart({ base }: { base: string }) {
  const { data } = useLoad(() => api<{ at: string; metric: string; value: number }[]>(`${base}/readings`), [base]);
  if (!data) return null;
  if (!data.length) return <p className="muted">{t('No readings in the last seven days.')}</p>;
  return (
    <>{[['SOIL_MOISTURE', 'Soil moisture (%)'], ['TEMPERATURE', 'Temperature (°C)'], ['LIGHT', 'Light (lux)']].map(([metric, title]) => {
      const points = data.filter((d) => d.metric === metric);
      if (points.length < 2) return null;
      const t0 = Date.parse(points[0].at), t1 = Date.parse(points[points.length - 1].at);
      const low = Math.min(...points.map((p) => p.value)), high = Math.max(...points.map((p) => p.value));
      const line = points.map((p) => `${((Date.parse(p.at) - t0) / (t1 - t0 || 1)) * 300},${70 - ((p.value - low) / (high - low || 1)) * 60}`).join(' ');
      return (
        <figure key={metric}><figcaption>{title}: {low.toFixed(0)}{' '}{t('to')}{' '}{high.toFixed(0)}</figcaption>
          <svg className="chart" viewBox="0 0 300 80" role="img" aria-label={`${title} over time`}><polyline points={line} fill="none" stroke="var(--green)" strokeWidth="2" /></svg>
        </figure>
      );
    })}</>
  );
}

export function SensorsSection({ gardenId, owner }: { gardenId: string; owner: boolean }) {
  const devices = useLoad(() => api<Device[]>(`/gardens/${gardenId}/devices`), [gardenId]);
  const insights = useLoad(() => api<{ insights: string[] }>(`/gardens/${gardenId}/insights`), [gardenId]);
  const [key, setKey] = useState('');
  const [shown, setShown] = useState('');
  const [runs, setRuns] = useState(0);
  return (
    <>
      <section>
        <h2>{t('Looking ahead')}</h2>
        <p className="muted">{t('Simple estimates from your own records and sensors, not a trained prediction model.')}</p>
        <State data={insights.data} error={insights.error}>{() => insights.data!.insights.length
          ? <ul className="list">{insights.data!.insights.map((i) => <li key={i}>{i}</li>)}</ul>
          : <p className="muted">{t('Not enough history yet.')}</p>}</State>
      </section>
      <section>
        <h2>{t('Sensors')}</h2>
        <State data={devices.data} error={devices.error}>{() => (
          <ul className="list">{devices.data!.map((d) => (
            <li key={d.id}><div><strong>{d.name}</strong>
              <small>{d.soilMoisture !== null && `Soil ${d.soilMoisture}% `}{d.temperature !== null && `· ${d.temperature} °C `}{d.light !== null && `· ${d.light} lux`}
                {d.lastSeenAt ? ` · last heard ${new Date(d.lastSeenAt).toLocaleString()}` : ' · no readings yet'}{d.simulated && ' · SIMULATED'}</small>
              <button className="link" onClick={() => setShown(shown === d.id ? '' : d.id)}>{t('History')}</button>
              {owner && d.simulated && <button className="link" onClick={async () => { await api(`/gardens/${gardenId}/devices/${d.id}/simulate`, 'POST'); setRuns(runs + 1); devices.reload(); insights.reload(); }}>{t('Make up a day of readings')}</button>}
              <DeviceControl base={`/gardens/${gardenId}/devices/${d.id}`} owner={owner} />
              {shown === d.id && <Chart key={runs} base={`/gardens/${gardenId}/devices/${d.id}`} />}</div>
              {owner && <button className="ghost" onClick={async () => { if (confirm(`Remove ${d.name} and its readings?`)) { await api(`/gardens/${gardenId}/devices/${d.id}`, 'DELETE'); devices.reload(); } }}>{t('Remove')}</button>}</li>
          ))}</ul>
        )}</State>
        {owner && (
          <details><summary>{t('Add a sensor')}</summary>
            <p className="muted">{t('For a device you build or configure yourself that can send HTTPS requests. Devices send readings. One you mark as able to water may also fetch your requests from GET /api/v1/iot/commands.')}</p>
            <Form submit="Create device key" onSubmit={async (v) => { setKey((await api<{ key: string }>(`/gardens/${gardenId}/devices`, 'POST', { name: v.name, minSoilMoisture: num(v.min), simulated: v.simulated === 'on' })).key); devices.reload(); }}>
              <Field label={t('Name')}><input name="name" required maxLength={60} /></Field>
              <Field label={t('Warn below soil moisture (%)')}><input name="min" type="number" min="0" max="100" /></Field>
              <label className="check"><input type="checkbox" name="simulated" />{' '}{t('Simulated sensor, to try this out without hardware')}</label>
            </Form>
            {key && <p className="banner">{t('Copy this key now; it is not shown again:')}{' '}<code>{key}</code><br />
              {t('Send:')}{' '}<code>POST /api/v1/iot/readings</code>{' '}{t('with header')}{' '}<code>X-Device-Key</code>{' '}{t('and body')}{' '}<code>{'{"metric":"SOIL_MOISTURE","value":41}'}</code></p>}
          </details>
        )}
      </section>
    </>
  );
}
