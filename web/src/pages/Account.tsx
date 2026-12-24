import { useState } from 'react';
import { api, fetchBlob } from '../api';
import { Field, Form, useLoad } from '../ui';

export function AccountSection({ onDeleted }: { onDeleted: () => void }) {
  const consent = useLoad(() => api<{ granted: boolean }>('/ai/consent'));
  const [error, setError] = useState('');
  async function download() {
    setError('');
    try {
      const url = URL.createObjectURL(await fetchBlob('/account/export'));
      const a = document.createElement('a');
      a.href = url;
      a.download = 'greenviya-data.json';
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError((e as Error).message);
    }
  }
  return (
    <section><h2>Privacy and data</h2>
      <label className="check"><input type="checkbox" checked={consent.data?.granted ?? false} disabled={!consent.data}
        onChange={async (e) => { await api('/ai/consent', 'PUT', { granted: e.target.checked }); consent.reload(); }} />
        Allow AI features to send my photos, questions and plant list to the AI service</label>
      <p><button className="ghost" onClick={download}>Download my data</button></p>
      {error && <p className="error">{error}</p>}
      <details><summary>Delete my account</summary>
        <p>This permanently deletes your account, the gardens you own and everything in them. It cannot be undone.</p>
        <Form submit="Delete permanently" onSubmit={async (v) => { await api('/account/delete', 'POST', v); onDeleted(); }}>
          <Field label="Your password"><input name="password" type="password" required autoComplete="current-password" /></Field>
        </Form>
      </details>
    </section>
  );
}
