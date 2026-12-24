import { useState } from 'react';
import { cachedDue, enqueue, pending } from './offline';
import { Empty, date, label } from './ui';
import { t } from './i18n';

export function OfflinePage() {
  const [queue, setQueue] = useState(pending);
  const items = cachedDue().filter((d) => !queue.some((q) => q.scheduleId === d.scheduleId));
  return (
    <main className="auth">
      <h1>{t('You are offline')}</h1>
      <p className="muted">{t('This is the care list saved on this device. What you mark done is sent when you are back online.')}</p>
      {items.length ? (
        <ul className="list">{items.map((d) => (
          <li key={d.scheduleId}>
            <div><strong>{label(d.careType)} {d.plantName}</strong><small>{d.gardenName}{' '}{t('· due')}{' '}{date(d.dueOn)}</small></div>
            <button onClick={() => {
              enqueue({ scheduleId: d.scheduleId, body: { soil: d.careType === 'WATER' ? 'OK' : undefined, clientRef: crypto.randomUUID() } });
              setQueue(pending());
            }}>{t('Done')}</button>
          </li>
        ))}</ul>
      ) : <Empty title={t('Nothing saved as due')} />}
      {queue.length > 0 && <p role="status">{queue.length}{' '}{t('waiting to be sent.')}</p>}
      <button className="ghost" onClick={() => location.reload()}>{t('Try again')}</button>
    </main>
  );
}
