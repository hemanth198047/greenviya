import { useState } from 'react';
import { signIn } from '../api';
import { LANGUAGES, language, setLanguage, t } from '../i18n';
import { Field, Form } from '../ui';

export function AuthPage({ onDone }: { onDone: () => void }) {
  const [register, setRegister] = useState(false);
  const [lang, setLang] = useState(language);
  return (
    <main className="auth">
      <img src="/icon.svg" alt="" width="56" height="56" />
      <h1>Greenviya</h1>
      <p className="muted">Grow Life. Restore Nature. Together.</p>
      <select aria-label="Language" value={lang} onChange={(e) => { setLanguage(e.target.value); setLang(e.target.value); }}>
        {LANGUAGES.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
      </select>
      <Form key={String(register)} submit={t(register ? 'Create account' : 'Sign in')} reset={false}
        onSubmit={async (v) => {
          await signIn(register ? '/auth/register' : '/auth/login', register ? { ...v, adultConfirmed: v.adultConfirmed === 'on' } : v);
          onDone();
        }}>
        {register && <Field label={t('Your name')}><input name="displayName" required maxLength={80} autoComplete="name" /></Field>}
        <Field label={t('Email')}><input name="email" type="email" required autoComplete="email" /></Field>
        <Field label={register ? `${t('Password')} (10+)` : t('Password')}>
          <input name="password" type="password" required minLength={register ? 10 : 1} maxLength={72}
            autoComplete={register ? 'new-password' : 'current-password'} />
        </Field>
        {register && <label className="check"><input type="checkbox" name="adultConfirmed" required /> {t('I am 18 or older')}</label>}
      </Form>
      <button className="link" onClick={() => setRegister(!register)}>
        {t(register ? 'I already have an account' : 'Create a new account')}
      </button>
    </main>
  );
}
