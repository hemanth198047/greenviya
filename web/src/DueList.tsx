import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from './api';
import type { Due } from './types';
import { Empty, date, label } from './ui';

export function DueList({ items, onChange }: { items: Due[]; onChange: () => void }) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState('');
  async function act(d: Due, path: string, body: unknown) {
    setBusy(d.scheduleId);
    setError('');
    try {
      await api(`/care/schedules/${d.scheduleId}/${path}`, 'POST', body);
      onChange();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy('');
    }
  }
  if (!items.length) return <Empty title="Nothing due"><p>Your plants are up to date.</p></Empty>;
  return (
    <ul className="list">
      {error && <li className="error" role="alert">{error}</li>}
      {items.map((d) => (
        <li key={d.scheduleId}>
          <div>
            <strong>{label(d.careType)} <Link to={`/plants/${d.plantId}`}>{d.plantName}</Link></strong>
            <small>{d.gardenName} · due {date(d.dueOn)} · {d.reason}</small>
            {d.advice && <small className="advice">{d.advice}</small>}
          </div>
          <div className="actions">
            {d.careType === 'WATER' ? (
              (['DRY', 'OK', 'WET'] as const).map((soil) => (
                <button key={soil} disabled={busy === d.scheduleId} className={soil === 'OK' ? '' : 'ghost'}
                  title={`Soil was ${soil.toLowerCase()}`}
                  onClick={() => act(d, 'complete', { soil, clientRef: crypto.randomUUID() })}>
                  {soil === 'OK' ? 'Watered' : `Soil ${soil.toLowerCase()}`}
                </button>
              ))
            ) : (
              <button disabled={busy === d.scheduleId} onClick={() => act(d, 'complete', { clientRef: crypto.randomUUID() })}>Done</button>
            )}
            <button className="ghost" disabled={busy === d.scheduleId} onClick={() => act(d, 'snooze', { days: 1 })}>Tomorrow</button>
          </div>
        </li>
      ))}
    </ul>
  );
}
