import { useState } from 'react';
import { api, signIn } from '../api';
import { useLoad } from '../ui';
import { GoogleButton } from './GoogleButton';
import { LANGUAGES, language, setLanguage, t } from '../i18n';
import { Field, Form } from '../ui';

export function AuthPage({ onDone }: { onDone: () => void }) {
  const [register, setRegister] = useState(false);
  const [forgot, setForgot] = useState(false);
  const [sent, setSent] = useState(false);
  const [needCode, setNeedCode] = useState(false);
  const config = useLoad(() => api<{ emailEnabled: boolean; googleClientId: string }>('/config/public'));
  const [lang, setLang] = useState(language);
  return (
    <main className="auth">
      <img src="/icon.svg" alt="" width="56" height="56" />
      <h1>Greenviya</h1>
      <p className="muted">{t('Grow Life. Restore Nature. Together.')}</p>
      <select aria-label={t('Language')} value={lang} onChange={(e) => { setLanguage(e.target.value); setLang(e.target.value); }}>
        {LANGUAGES.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
      </select>
      <Form key={String(register)} submit={t(register ? 'Create account' : 'Sign in')} reset={false}
        onSubmit={async (v) => {
          try {
            await signIn(register ? '/auth/register' : '/auth/login', register ? { ...v, adultConfirmed: v.adultConfirmed === 'on' } : v);
          } catch (e) {
            if ((e as Error).message.includes('authenticator')) setNeedCode(true);
            throw e;
          }
          onDone();
        }}>
        {register && <Field label={t('Your name')}><input name="displayName" required maxLength={80} autoComplete="name" /></Field>}
        <Field label={t('Email')}><input name="email" type="email" required autoComplete="email" /></Field>
        <Field label={register ? `${t('Password')} (10+)` : t('Password')}>
          <input name="password" type="password" required minLength={register ? 10 : 1} maxLength={72}
            autoComplete={register ? 'new-password' : 'current-password'} />
        </Field>
        {!register && needCode && <Field label={t('Code from your app, or a recovery code')}><input name="code" maxLength={20} autoComplete="one-time-code" autoFocus /></Field>}
        {register && <label className="check"><input type="checkbox" name="adultConfirmed" required /> {t('I am 18 or older')}</label>}
      </Form>
      {config.data?.googleClientId && <GoogleButton clientId={config.data.googleClientId} onDone={onDone} />}
      {!register && config.data?.emailEnabled && <button className="link" onClick={() => setForgot(!forgot)}>{t('Forgot your password?')}</button>}
      {forgot && !register && (sent ? <p role="status">{t('If that address has an account, a reset link is on its way.')}</p> : (
        <Form submit="Email me a reset link" onSubmit={async (v) => { await api('/auth/forgot', 'POST', v); setSent(true); }}>
          <Field label={t('Email')}><input name="email" type="email" required autoComplete="email" /></Field>
        </Form>
      ))}
      <button className="link" onClick={() => setRegister(!register)}>
        {t(register ? 'I already have an account' : 'Create a new account')}
      </button>
      <p><small><a href="/privacy">{t('Privacy policy')}</a> · <a href="/terms">{t('Terms of use')}</a></small></p>
    </main>
  );
}
