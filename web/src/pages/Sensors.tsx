import { useState } from 'react';
import { api } from '../api';
import { Field, Form, State, num, useLoad } from '../ui';

interface Device { id: string; name: string; minSoilMoisture: number | null; lastSeenAt: string | null; soilMoisture: number | null; temperature: number | null; light: number | null }

export function SensorsSection({ gardenId, owner }: { gardenId: string; owner: boolean }) {
  const devices = useLoad(() => api<Device[]>(`/gardens/${gardenId}/devices`), [gardenId]);
  const insights = useLoad(() => api<{ insights: string[] }>(`/gardens/${gardenId}/insights`), [gardenId]);
  const [key, setKey] = useState('');
  return (
    <>
      <section>
        <h2>Looking ahead</h2>
        <p className="muted">Simple estimates from your own records and sensors, not a trained prediction model.</p>
        <State data={insights.data} error={insights.error}>{() => insights.data!.insights.length
          ? <ul className="list">{insights.data!.insights.map((i) => <li key={i}>{i}</li>)}</ul>
          : <p className="muted">Not enough history yet.</p>}</State>
      </section>
      <section>
        <h2>Sensors</h2>
        <State data={devices.data} error={devices.error}>{() => (
          <ul className="list">{devices.data!.map((d) => (
            <li key={d.id}><div><strong>{d.name}</strong>
              <small>{d.soilMoisture !== null && `Soil ${d.soilMoisture}% `}{d.temperature !== null && `· ${d.temperature} °C `}{d.light !== null && `· ${d.light} lux`}
                {d.lastSeenAt ? ` · last heard ${new Date(d.lastSeenAt).toLocaleString()}` : ' · no readings yet'}</small></div>
              {owner && <button className="ghost" onClick={async () => { if (confirm(`Remove ${d.name} and its readings?`)) { await api(`/gardens/${gardenId}/devices/${d.id}`, 'DELETE'); devices.reload(); } }}>Remove</button>}</li>
          ))}</ul>
        )}</State>
        {owner && (
          <details><summary>Add a sensor</summary>
            <p className="muted">For a device you build or configure yourself that can send HTTPS requests. Greenviya only receives readings.</p>
            <Form submit="Create device key" onSubmit={async (v) => { setKey((await api<{ key: string }>(`/gardens/${gardenId}/devices`, 'POST', { name: v.name, minSoilMoisture: num(v.min) })).key); devices.reload(); }}>
              <Field label="Name"><input name="name" required maxLength={60} /></Field>
              <Field label="Warn below soil moisture (%)"><input name="min" type="number" min="0" max="100" /></Field>
            </Form>
            {key && <p className="banner">Copy this key now; it is not shown again: <code>{key}</code><br />
              Send: <code>POST /api/v1/iot/readings</code> with header <code>X-Device-Key</code> and body <code>{'{"metric":"SOIL_MOISTURE","value":41}'}</code></p>}
          </details>
        )}
      </section>
    </>
  );
}
