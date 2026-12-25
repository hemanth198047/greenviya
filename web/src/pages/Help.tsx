import { Picture } from './Shared';
import { useState } from 'react';
import { api } from '../api';
import { Empty, Field, Form, State, date, label, useLoad } from '../ui';
import { t as tr } from '../i18n';

interface Ticket { id: string; subject: string; status: string; updatedAt: string }
interface Message { fromStaff: boolean; body: string; createdAt: string }

/** One conversation. `base` is the person's own path or the administrator's. */
export function Thread({ base, onSent, staff }: { base: string; onSent: () => void; staff?: boolean }) {
  const messages = useLoad(() => api<Message[]>(base), [base]);
  return (
    <div className="comments">
      <State data={messages.data} error={messages.error}>{() => <>{messages.data!.map((m, i) => <div key={i}><small>{m.fromStaff ? 'Support' : staff ? 'Member' : 'You'} · {date(m.createdAt)}</small><p className="pre">{m.body}</p></div>)}</>}</State>
      <Form submit="Send reply" onSubmit={async (v) => { await api(`${base}${v.close === 'on' ? '?close=true' : ''}`, 'POST', { body: v.body }); messages.reload(); onSent(); }}>
        <Field label={tr('Reply')}><textarea name="body" required maxLength={3000} /></Field>
        {staff && <label className="check"><input type="checkbox" name="close" />{' '}{tr('Close this request')}</label>}
      </Form>
    </div>
  );
}

export function HelpPage() {
  const tickets = useLoad(() => api<Ticket[]>('/support'));
  const [open, setOpen] = useState('');
  return (
    <>
      <h1>{tr('Help and support')}</h1>
      <Form submit="Send request" onSubmit={async (v) => { await api('/support', 'POST', v); tickets.reload(); }}>
        <Field label={tr('Subject')}><input name="subject" required maxLength={120} /></Field>
        <Field label={tr('How can we help?')}><textarea name="body" required maxLength={3000} /></Field>
      </Form>
      <State data={tickets.data} error={tickets.error}>{() => tickets.data!.length ? <ul className="list">{tickets.data!.map((t) => (
        <li key={t.id}><div><button className="link" onClick={() => setOpen(open === t.id ? '' : t.id)}>{t.subject}</button>
          <small>{label(t.status)} · {date(t.updatedAt)}</small>{open === t.id && <><Picture kind="ticket" id={t.id} canEdit /><Thread base={`/support/${t.id}`} onSent={tickets.reload} /></>}</div></li>
      ))}</ul> : <Empty title={tr('No requests yet')} />}</State>
    </>
  );
}
