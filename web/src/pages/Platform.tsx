import { useState } from 'react';
import { api } from '../api';
import { Field, Form, Options, State, date, label, useLoad } from '../ui';
import { t } from '../i18n';

const fail = (e: Error) => alert(e.message);

export function AiSettings() {
  const s = useLoad(() => api<{ configured: boolean; usedToday: number; dailyLimit: number; savedMessages: number }>('/ai/status'), []);
  return (
    <section><h2>{t('AI use')}</h2>
      <State data={s.data} error={s.error}>{() => <>
        <p>{s.data!.configured ? `${t('Used today:')} ${s.data!.usedToday} / ${s.data!.dailyLimit}` : t('AI is not configured on this server.')}</p>
        <button type="button" className="ghost" disabled={!s.data!.savedMessages} onClick={() => { if (confirm(t('Delete your companion conversation?'))) api('/ai/history', 'DELETE').then(s.reload).catch(fail); }}>
          {t('Delete companion history')} ({s.data!.savedMessages})</button>
      </>}</State>
    </section>
  );
}

export function Sightings() {
  const [r, setR] = useState<{ configured: string[]; sightings: { source: string; commonName: string; scientificName: string; seenOn: string; link: string }[] }>();
  const out = (href: string, text: string) => <li><a href={href} target="_blank" rel="noreferrer noopener">{text}</a></li>;
  return (
    <section><h2>{t('Citizen science')}</h2>
      <p className="muted">{t('Records made here stay in Greenviya. To contribute to research, also record them with these projects.')}</p>
      <ul>{out('https://www.inaturalist.org', 'iNaturalist')}{out('https://ebird.org', 'eBird')}{out('https://www.gbif.org', 'GBIF')}</ul>
      <button type="button" className="ghost" onClick={() => navigator.geolocation.getCurrentPosition(
        (p) => api<NonNullable<typeof r>>(`/citizen-science/nearby?lat=${p.coords.latitude.toFixed(1)}&lon=${p.coords.longitude.toFixed(1)}`).then(setR).catch(fail),
        () => alert(t('Location was not shared')))}>{t('Recent public sightings near me')}</button>
      {r && (r.configured.length
        ? <ul className="list">{r.sightings.map((s, i) => <li key={i}><div><a href={s.link} target="_blank" rel="noreferrer noopener">{s.commonName}</a><small>{s.scientificName} · {s.seenOn} · {s.source}</small></div></li>)}</ul>
        : <p className="muted">{t('No sightings service is configured on this server.')}</p>)}
    </section>
  );
}

export function Timeline() {
  const list = useLoad(() => api<{ on: string; kind: string; title: string; detail: string }[]>('/journal/timeline'), []);
  return (
    <details><summary>{t('Timeline')}</summary>
      <ul className="list">{list.data?.map((e, i) => <li key={i}><div><strong>{date(e.on)} · {label(e.kind)}</strong><small>{e.title} {e.detail}</small></div></li>)}</ul>
    </details>
  );
}

export function Staff() {
  const list = useLoad(() => api<{ userId: string; email: string; role: string }[]>('/admin/staff'), []);
  const requests = useLoad(() => api<{ sinceStart: number; serverErrors: number; averageMillis: number }>('/admin/requests'), []);
  const cost = useLoad(() => api<{ priced: boolean; estimate: number }>('/admin/ai-cost'), []);
  return (
    <section><h2>{t('Staff and health')}</h2>
      {requests.data && <p>{t('Requests since start:')} {requests.data.sinceStart} · {t('Server errors:')} {requests.data.serverErrors} · {requests.data.averageMillis} ms</p>}
      {cost.data && <p>{cost.data.priced ? `${t('Estimated AI cost, 30 days:')} ${cost.data.estimate}` : t('Set AI prices on the server to see cost estimates.')}</p>}
      <ul className="list">{list.data?.map((m) => <li key={m.userId + m.role}><small>{m.email}: {label(m.role)}</small>
        <button className="link" onClick={() => api(`/admin/staff/${m.userId}/${m.role}`, 'DELETE').then(list.reload).catch(fail)}>{t('Remove')}</button></li>)}</ul>
      <Form submit={t('Give role')} onSubmit={async (v) => { await api('/admin/staff', 'POST', v); list.reload(); }}>
        <div className="grid2"><Field label={t('Email')}><input name="email" type="email" required /></Field>
          <Field label={t('Role')}><select name="role"><Options values={['SUPPORT', 'MODERATION', 'CONTENT']} /></select></Field></div>
      </Form>
    </section>
  );
}
