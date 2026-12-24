import { useEffect, useRef, useState } from 'react';
import { signIn } from '../api';
import { t } from '../i18n';

interface Gis {
  accounts: { id: {
    initialize: (options: { client_id: string; callback: (r: { credential: string }) => void }) => void;
    renderButton: (parent: HTMLElement, options: Record<string, string>) => void;
  } };
}

/** Loads Google's script only when the server has Google sign-in configured. */
export function GoogleButton({ clientId, onDone }: { clientId: string; onDone: () => void }) {
  const slot = useRef<HTMLDivElement>(null);
  const adult = useRef(false);
  const [error, setError] = useState('');
  useEffect(() => {
    const draw = () => {
      const google = (window as unknown as { google?: Gis }).google;
      if (!google || !slot.current) return;
      google.accounts.id.initialize({
        client_id: clientId,
        callback: (r) => { const send = (code?: string) => signIn('/auth/google', { credential: r.credential, adultConfirmed: adult.current, code }).then(onDone);
          send().catch((e: Error) => {
            if (!e.message.includes('authenticator')) return setError(e.message);
            const code = prompt(e.message);
            if (code) send(code).catch((x: Error) => setError(x.message));
          }); },
      });
      google.accounts.id.renderButton(slot.current, { theme: 'outline', size: 'large', text: 'continue_with' });
    };
    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.onload = draw;
    document.head.appendChild(script);
    return () => { script.remove(); };
  }, [clientId, onDone]);
  return (
    <>
      <label className="check"><input type="checkbox" onChange={(e) => { adult.current = e.target.checked; }} />{' '}{t('I am 18 or older (needed for a new Google account)')}</label>
      <div ref={slot} />
      {error && <p className="error" role="alert">{error}</p>}
    </>
  );
}
