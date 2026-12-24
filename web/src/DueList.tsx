import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ApiError, api } from './api';
import { enqueue, type Pending } from './offline';
import type { Due } from './types';
import { Empty, date, label } from './ui';
import { t } from './i18n';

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
      // A network failure (not a server refusal) is queued and sent later.
      if (path === 'complete' && !(e instanceof ApiError)) {
        enqueue({ scheduleId: d.scheduleId, body: body as Pending['body'] });
        setError('No connection. Saved on this device; it will be sent when you are back online.');
        return;
      }
      setError((e as Error).message);
    } finally {
      setBusy('');
    }
  }
  if (!items.length) return <Empty title={t('Nothing due')}><p>{t('Your plants are up to date.')}</p></Empty>;
  return (
    <ul className="list">
      {error && <li className="error" role="alert">{error}</li>}
      {items.map((d) => (
        <li key={d.scheduleId}>
          <div>
            <strong>{label(d.careType)} <Link to={`/plants/${d.plantId}`}>{d.plantName}</Link></strong>
            <small>{d.gardenName}{' '}{t('· due')}{' '}{date(d.dueOn)} · {d.reason}</small>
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
              <button disabled={busy === d.scheduleId} onClick={() => act(d, 'complete', { clientRef: crypto.randomUUID() })}>{t('Done')}</button>
            )}
            <button className="ghost" disabled={busy === d.scheduleId} onClick={() => act(d, 'snooze', { days: 1 })}>{t('Tomorrow')}</button>
          </div>
        </li>
      ))}
    </ul>
  );
}
