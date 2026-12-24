import { useState } from 'react';
import { signIn } from '../api';
import { Field, Form } from '../ui';

export function AuthPage({ onDone }: { onDone: () => void }) {
  const [register, setRegister] = useState(false);
  return (
    <main className="auth">
      <img src="/icon.svg" alt="" width="56" height="56" />
      <h1>Greenviya</h1>
      <p className="muted">Grow Life. Restore Nature. Together.</p>
      <Form key={String(register)} submit={register ? 'Create account' : 'Sign in'} reset={false}
        onSubmit={async (v) => {
          await signIn(register ? '/auth/register' : '/auth/login', register ? { ...v, adultConfirmed: v.adultConfirmed === 'on' } : v);
          onDone();
        }}>
        {register && <Field label="Your name"><input name="displayName" required maxLength={80} autoComplete="name" /></Field>}
        <Field label="Email"><input name="email" type="email" required autoComplete="email" /></Field>
        <Field label={register ? 'Password (at least 10 characters)' : 'Password'}>
          <input name="password" type="password" required minLength={register ? 10 : 1} maxLength={72}
            autoComplete={register ? 'new-password' : 'current-password'} />
        </Field>
        {register && <label className="check"><input type="checkbox" name="adultConfirmed" required /> I am 18 or older</label>}
      </Form>
      <button className="link" onClick={() => setRegister(!register)}>
        {register ? 'I already have an account' : 'Create a new account'}
      </button>
    </main>
  );
}
