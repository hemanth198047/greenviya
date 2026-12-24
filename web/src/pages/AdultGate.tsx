import { useState, type ReactNode } from 'react';
import { api } from '../api';
import { Form, State, useLoad } from '../ui';

/** Shown to accounts created before sign-up asked for the confirmation. The server enforces it too. */
export function AdultGate({ children }: { children: ReactNode }) {
  const me = useLoad(() => api<{ adultConfirmed: boolean }>('/me/id'), []);
  const [confirmed, setConfirmed] = useState(false);
  return (
    <State data={me.data} error={me.error}>{() => me.data!.adultConfirmed || confirmed ? <>{children}</> : (
      <>
        <h1>For adults only</h1>
        <p className="muted">Features that connect you with other people are for those aged 18 or older.</p>
        <Form submit="Continue" onSubmit={async () => { await api('/me/confirm-adult', 'POST', { adultConfirmed: true }); setConfirmed(true); }}>
          <label className="check"><input type="checkbox" required /> I am 18 or older</label>
        </Form>
      </>
    )}</State>
  );
}
