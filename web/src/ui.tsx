import { t } from './i18n';
import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from 'react';

export function useLoad<T>(load: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState('');
  const [version, setVersion] = useState(0);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const run = useCallback(load, deps);
  useEffect(() => {
    let live = true;
    setError('');
    run().then((d) => live && setData(d)).catch((e: Error) => live && setError(e.message));
    return () => { live = false; };
  }, [run, version]);
  return { data, error, reload: () => setVersion((v) => v + 1) };
}

export function State({ data, error, children }: { data: unknown; error: string; children: () => ReactNode }) {
  if (error) return <p className="error" role="alert">{error}{error.includes('suspended') && <> <a href="/appeal">{t('Appeal')}</a></>}</p>;
  if (data === undefined) return <p className="muted" role="status">{t('Loading…')}</p>;
  return <>{children()}</>;
}

export const Empty = ({ title, children }: { title: string; children?: ReactNode }) => (
  <div className="empty"><h3>{title}</h3>{children}</div>
);

export const Field = ({ label, children }: { label: string; children: ReactNode }) => (
  <label className="field"><span>{label}</span>{children}</label>
);

/** Form with busy and error handling. Values are read from named inputs. */
export function Form({ onSubmit, submit, children, reset = true }: {
  onSubmit: (values: Record<string, string>) => Promise<unknown>; submit: string; children: ReactNode; reset?: boolean;
}) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function handle(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    setBusy(true);
    setError('');
    try {
      await onSubmit(Object.fromEntries(new FormData(form)) as Record<string, string>);
      if (reset) form.reset();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <form onSubmit={handle} className="form">
      {children}
      {error && <p className="error" role="alert">{error}</p>}
      <button type="submit" disabled={busy}>{busy ? t('Saving…') : submit}</button>
    </form>
  );
}

export const Options = ({ values }: { values: string[] }) => (
  <>{values.map((v) => <option key={v} value={v}>{label(v)}</option>)}</>
);

export const label = (v: string) => v.charAt(0) + v.slice(1).toLowerCase().replace(/_/g, ' ');
export const num = (v: string) => (v === '' || v === undefined ? null : Number(v));
export const text = (v: string) => (v?.trim() ? v.trim() : null);
export const today = () => new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
export const date = (v: string) => new Date(v).toLocaleDateString(undefined, { day: 'numeric', month: 'short' });
