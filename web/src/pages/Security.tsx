import QRCode from 'qrcode';
import { useState } from 'react';
import { api } from '../api';
import { Field, Form, State, date, label, useLoad } from '../ui';
import { inr } from '../money';
import { t } from '../i18n';

const fail = (e: Error) => alert(e.message);

export function TwoStep() {
  const s = useLoad(() => api<{ enabled: boolean }>('/account/mfa'), []);
  const [setup, setSetup] = useState<{ secret: string; image: string }>();
  const [codes, setCodes] = useState<string[]>();
  return (
    <section><h2>{t('Two-step sign-in')}</h2>
      <State data={s.data} error={s.error}>{() => s.data!.enabled ? <>
        <p>{t('On. Signing in needs your password and a code.')}</p>
        <Form submit={t('Turn off')} onSubmit={async (v) => { await api('/account/mfa/disable', 'POST', v); setCodes(undefined); s.reload(); }}>
          <Field label={t('Code from your app, or a recovery code')}><input name="code" required maxLength={20} autoComplete="one-time-code" /></Field>
        </Form>
      </> : setup ? <>
        <p>{t('Scan with an authenticator app, or type the key into it. Then enter the code it shows.')}</p>
        <img src={setup.image} alt={t('Setup QR code')} width="200" height="200" />
        <p><code>{setup.secret}</code></p>
        <Form submit={t('Turn on')} onSubmit={async (v) => { setCodes((await api<{ recoveryCodes: string[] }>('/account/mfa/confirm', 'POST', v)).recoveryCodes); setSetup(undefined); s.reload(); }}>
          <Field label={t('Code')}><input name="code" required inputMode="numeric" pattern="[0-9]{6}" autoComplete="one-time-code" /></Field>
        </Form>
      </> : <button type="button" onClick={() => api<{ secret: string; uri: string }>('/account/mfa/setup', 'POST').then(async (r) => setSetup({ secret: r.secret, image: await QRCode.toDataURL(r.uri) })).catch(fail)}>{t('Set up')}</button>}</State>
      {codes && <div className="banner"><p>{t('Save these recovery codes now. Each works once and they are not shown again.')}</p><p><code>{codes.join('  ')}</code></p></div>}
    </section>
  );
}

export function Specialists() {
  const list = useLoad(() => api<{ key: string; name: string; job: string }[]>('/specialists'), []);
  const [key, setKey] = useState('care');
  const [advice, setAdvice] = useState<{ summary: string; points: string[]; cautions: string[]; proposedTasks: { title: string; dueOn: string }[]; readFrom: string[] }>();
  const [added, setAdded] = useState<string[]>([]);
  return (
    <details><summary>{t('Specialist assistants')}</summary>
      <Field label={t('Assistant')}><select value={key} onChange={(e) => { setKey(e.target.value); setAdvice(undefined); }}>
        {list.data?.map((x) => <option key={x.key} value={x.key}>{t(x.name)}: {t(x.job)}</option>)}</select></Field>
      <Form submit={t('Ask')} reset={false} onSubmit={async (v) => { setAdded([]); setAdvice(await api(`/specialists/${key}`, 'POST', v)); }}>
        <Field label={t('Your question')}><textarea name="question" required maxLength={1000} /></Field>
      </Form>
      {advice && <div>
        <p className="pre">{advice.summary}</p>
        <ul>{advice.points.map((p) => <li key={p}>{p}</li>)}</ul>
        {advice.cautions.map((c) => <p key={c} className="banner warn">{c}</p>)}
        <ul className="list">{advice.proposedTasks.map((x) => <li key={x.title}><div>{x.title}<small>{date(x.dueOn)}</small></div>
          <button className="ghost" disabled={added.includes(x.title)} onClick={() => api('/tasks', 'POST', x).then(() => setAdded([...added, x.title])).catch(fail)}>{added.includes(x.title) ? t('Added') : t('Add to tasks')}</button></li>)}</ul>
        <small className="muted">{t('Read from your records:')} {advice.readFrom.map((r) => label(r.toUpperCase())).join(', ')}. {t('AI advice; check important points.')}</small>
      </div>}
    </details>
  );
}

interface Statement { businessId: string; business: string; month: string; orders: number; salesMinor: number; commissionMinor: number; settledMinor: number; currency: string }

export function CommissionStatements({ path, admin, payable }: { path: string; admin?: boolean; payable?: boolean }) {
  const list = useLoad(() => api<Statement[]>(path), [path]);
  return (
    <details><summary>{t('Commission statements')}</summary>
      <ul className="list">{list.data?.map((s) => { const due = s.commissionMinor - s.settledMinor; return <li key={s.businessId + s.month}>
        <div><strong>{s.month.slice(0, 7)}{admin ? ` · ${s.business}` : ''}</strong><small>{t('Orders')}: {s.orders} · {inr(s.salesMinor, s.currency)} · {t('Commission')}: {inr(s.commissionMinor, s.currency)} · {t('Due')}: {inr(due, s.currency)}</small></div>
        {payable && due >= 100 && s.currency === 'INR' && <button onClick={() => api<{ url: string }>(`/market/businesses/${s.businessId}/commission/${s.month}/pay`, 'POST').then((r) => location.assign(r.url)).catch(fail)}>{t('Pay')}</button>}
        {admin && due > 0 && <button className="ghost" onClick={() => { const reference = prompt(t('Payment reference')); if (reference !== null) api(`/admin/commission/${s.businessId}/${s.month}`, 'POST', { reference }).then(list.reload).catch(fail); }}>{t('Mark received')}</button>}
      </li>; })}</ul>
    </details>
  );
}

export function Retention() {
  const list = useLoad(() => api<{ week: string; joined: number; week1: number; week4: number }[]>('/admin/retention'), []);
  return (
    <details><summary>{t('Retention')}</summary>
      <table><thead><tr><th>{t('Week joined')}</th><th>{t('Joined')}</th><th>{t('Active in week 2')}</th><th>{t('Active in week 5')}</th></tr></thead>
        <tbody>{list.data?.map((r) => <tr key={r.week}><td>{r.week}</td><td>{r.joined}</td><td>{r.week1}</td><td>{r.week4}</td></tr>)}</tbody></table>
    </details>
  );
}

export function SearchIndex() {
  const s = useLoad(() => api<{ semantic: boolean }>('/admin/library'), []);
  const [done, setDone] = useState<number>();
  if (!s.data) return null;
  return (
    <details><summary>{t('Search by meaning')}</summary>
      {s.data.semantic ? <><button onClick={() => api<{ entries: number }>('/admin/library/index', 'POST').then((r) => setDone(r.entries)).catch(fail)}>{t('Rebuild the index')}</button>{done !== undefined && <p role="status">{t('Entries indexed')}: {done}</p>}</>
        : <p className="muted">{t('Not configured on this server.')}</p>}
    </details>
  );
}
