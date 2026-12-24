import { useState } from 'react';
import { api } from '../api';
import { Field, Form } from '../ui';

const tokenFromHash = () => new URLSearchParams(location.hash.slice(1)).get('token') ?? '';

export function ResetPage() {
  const [token] = useState(tokenFromHash);
  const [done, setDone] = useState(false);
  return (
    <main className="auth">
      <h1>Choose a new password</h1>
      {done ? <p role="status">Password changed. <a href="/">Sign in</a></p> : (
        <Form submit="Change password" onSubmit={async (v) => { await api('/auth/reset', 'POST', { token, password: v.password }); setDone(true); }}>
          <Field label="New password (at least 10 characters)"><input name="password" type="password" required minLength={10} maxLength={72} autoComplete="new-password" /></Field>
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
      <h1>Confirm your email</h1>
      {done ? <p role="status">Thank you, your address is confirmed. <a href="/">Continue</a></p>
        : <Form submit="Confirm my address" onSubmit={async () => { await api('/auth/verify', 'POST', { token }); setDone(true); }}><></></Form>}
    </main>
  );
}
