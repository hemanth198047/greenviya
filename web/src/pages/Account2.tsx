import { useState } from 'react';
import { api } from '../api';
import { inr } from '../money';
import { State, date, label, useLoad } from '../ui';
import { t } from '../i18n';

interface Billing { onSale: boolean; priceMinor: number; payments: { amountMinor: number; status: string; createdAt: string; periodEnd: string | null }[] }

export function EmailStatus() {
  const { data } = useLoad(() => api<{ verified: boolean; available: boolean }>('/me/email'));
  const [note, setNote] = useState('');
  if (!data) return null;
  if (data.verified) return <p className="muted">{t('Email address confirmed.')}</p>;
  if (!data.available) return <p className="muted">{t('Email address not confirmed. This server cannot send email.')}</p>;
  return (
    <p className="banner">{t('Please confirm your email address.')}{' '}
      <button className="link" onClick={() => api('/me/email/verification', 'POST').then(() => setNote('Sent. Check your inbox.')).catch((e: Error) => setNote(e.message))}>{t('Send the link again')}</button> {note}</p>
  );
}

export function BillingSection() {
  const billing = useLoad(() => api<Billing>('/me/billing'));
  const [error, setError] = useState('');
  return (
    <section>
      <h2>{t('Plus and billing')}</h2>
      <State data={billing.data} error={billing.error}>{() => <>
        {billing.data!.onSale ? <>
          <p>{t('Plus costs')}{' '}{inr(billing.data!.priceMinor)}{' '}{t('for 30 days and gives five times the daily AI requests. It does not renew by itself.')}</p>
          <button onClick={() => api<{ url: string }>('/me/billing/checkout', 'POST').then((r) => location.assign(r.url)).catch((e: Error) => setError(e.message))}>{t('Buy 30 days')}</button>
        </> : <p className="muted">{t('Plus is not on sale on this server.')}</p>}
        {error && <p className="error" role="alert">{error}</p>}
        <ul className="list">{billing.data!.payments.map((p, i) => (
          <li key={i}><div><strong>{inr(p.amountMinor)}</strong><small>{date(p.createdAt)} · {label(p.status)}{p.periodEnd && ` · Plus until ${date(p.periodEnd)}`}</small></div></li>
        ))}</ul>
      </>}</State>
    </section>
  );
}
