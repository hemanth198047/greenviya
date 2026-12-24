import { useState } from 'react';
import { api } from '../api';
import { Field, Form } from '../ui';
import { t } from '../i18n';

const tokenFromHash = () => new URLSearchParams(location.hash.slice(1)).get('token') ?? '';

export function ResetPage() {
  const [token] = useState(tokenFromHash);
  const [done, setDone] = useState(false);
  return (
    <main className="auth">
      <h1>{t('Choose a new password')}</h1>
      {done ? <p role="status">{t('Password changed.')}{' '}<a href="/">{t('Sign in')}</a></p> : (
        <Form submit="Change password" onSubmit={async (v) => { await api('/auth/reset', 'POST', { token, password: v.password }); setDone(true); }}>
          <Field label={t('New password (at least 10 characters)')}><input name="password" type="password" required minLength={10} maxLength={72} autoComplete="new-password" /></Field>
        </Form>
      )}
    </main>
  );
}

export function VerifyPage() {
  const [token] = useState(tokenFromHash);
  const [done, setDone] = useState(false);
  // A button, not automatic: some mail scanners open links.
  return (
    <main className="auth">
      <h1>{t('Confirm your email')}</h1>
      {done ? <p role="status">{t('Thank you, your address is confirmed.')}{' '}<a href="/">{t('Continue')}</a></p>
        : <Form submit="Confirm my address" onSubmit={async () => { await api('/auth/verify', 'POST', { token }); setDone(true); }}><></></Form>}
    </main>
  );
}
