import { useState } from 'react';
import { api } from '../api';
import { inr } from '../money';
import { State, date, label, useLoad } from '../ui';
import { t } from '../i18n';

interface Billing { plans: { plan: string; priceMinor: number }[]; onSale: boolean; priceMinor: number; payments: { plan: string; amountMinor: number; status: string; createdAt: string; periodEnd: string | null }[] }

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
      <h2>{t('Plans and billing')}</h2>
      <State data={billing.data} error={billing.error}>{() => <>
        {billing.data!.plans.map((x) => <p key={x.plan}>{label(x.plan)}: {inr(x.priceMinor)} {t('for 30 days.')}{' '}
          <button onClick={() => api<{ url: string }>('/me/billing/checkout', 'POST', { plan: x.plan }).then((r) => location.assign(r.url)).catch((e: Error) => setError(e.message))}>{t('Buy 30 days')}</button></p>)}
        {billing.data!.onSale ? <p className="muted">{t('Paid plans give five times the daily AI requests. They do not renew by themselves.')}</p> : <p className="muted">{t('No paid plan is on sale on this server.')}</p>}
        {error && <p className="error" role="alert">{error}</p>}
        <ul className="list">{billing.data!.payments.map((p, i) => (
          <li key={i}><div><strong>{inr(p.amountMinor)}</strong><small>{date(p.createdAt)} · {label(p.status)}{p.periodEnd && ` · ${label(p.plan)} → ${date(p.periodEnd)}`}</small></div></li>
        ))}</ul>
      </>}</State>
    </section>
  );
}
