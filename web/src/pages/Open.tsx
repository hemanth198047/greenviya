import { useState } from 'react';
import { api, fetchBlob } from '../api';
import { Field, Form, State, date, label, text, num, useLoad } from '../ui';
import { t } from '../i18n';

const fail = (e: Error) => alert(e.message);

export async function save(path: string, name: string) {
  const url = URL.createObjectURL(await fetchBlob(path));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  URL.revokeObjectURL(url);
}

export function AppealPage() {
  const s = useLoad(() => api<{ suspended: boolean; appeals: { id: string; message: string; status: string; answer: string | null; createdAt: string }[] }>('/me/appeal'), []);
  return (
    <section><h1>{t('Account suspension')}</h1>
      <State data={s.data} error={s.error}>{() => <>
        <p>{s.data!.suspended ? t('This account is suspended. You can ask for the decision to be looked at again.') : t('This account is not suspended.')}</p>
        <ul className="list">{s.data!.appeals.map((a) => <li key={a.id}><div>{a.message}<small>{date(a.createdAt)} · {label(a.status)} {a.answer ?? ''}</small></div></li>)}</ul>
        {s.data!.suspended && !s.data!.appeals.some((a) => a.status === 'OPEN') && <Form submit={t('Send appeal')} onSubmit={async (v) => { await api('/me/appeal', 'POST', v); s.reload(); }}>
          <Field label={t('What should be looked at again?')}><textarea name="message" required maxLength={2000} /></Field>
        </Form>}
      </>}</State>
    </section>
  );
}

export function Appeals() {
  const list = useLoad(() => api<{ id: string; email: string; message: string }[]>('/admin/appeals'), []);
  if (!list.data?.length) return null;
  const answer = (id: string, restore: boolean) => { const reply = prompt(t('Reply to the person')); if (reply !== null) api(`/admin/appeals/${id}`, 'POST', { restore, answer: reply }).then(list.reload).catch(fail); };
  return (
    <section><h2>{t('Appeals')}</h2>
      <ul className="list">{list.data.map((a) => <li key={a.id}><div><strong>{a.email}</strong><small>{a.message}</small></div>
        <button onClick={() => answer(a.id, true)}>{t('Restore account')}</button><button className="ghost" onClick={() => answer(a.id, false)}>{t('Keep suspended')}</button></li>)}</ul>
    </section>
  );
}

export function AuditSearch() {
  const [q, setQ] = useState('');
  const [rows, setRows] = useState<{ createdAt: string; action: string; detail: string | null }[]>();
  return (
    <details><summary>{t('Search the audit log')}</summary>
      <input aria-label={t('Search')} value={q} onChange={(e) => setQ(e.target.value)} />
      <button onClick={() => api<typeof rows>(`/admin/audit?q=${encodeURIComponent(q)}`).then(setRows).catch(fail)}>{t('Search')}</button>
      <button className="ghost" onClick={() => save(`/admin/audit/export?q=${encodeURIComponent(q)}`, 'audit.csv').catch(fail)}>{t('Download CSV')}</button>
      <ul>{rows?.map((r, i) => <li key={i}><small>{new Date(r.createdAt).toLocaleString()} {r.action} {r.detail}</small></li>)}</ul>
    </details>
  );
}

interface ProjectFields { id: string; name: string; goal: string; description: string | null; category: string; locality: string | null; visibility: string; targetTrees: number | null }

export function ProjectEdit({ project: p, done }: { project: ProjectFields; done: () => void }) {
  return (
    <details><summary>{t('Edit project')}</summary>
      <Form submit={t('Save')} reset={false} onSubmit={async (v) => {
        await api(`/projects/${p.id}`, 'PUT', { name: v.name, goal: v.goal, description: text(v.description), category: p.category, locality: text(v.locality), visibility: v.visibility, targetTrees: num(v.targetTrees) });
        done();
      }}>
        <Field label={t('Name')}><input name="name" required maxLength={120} defaultValue={p.name} /></Field>
        <Field label={t('Goal')}><input name="goal" required maxLength={500} defaultValue={p.goal} /></Field>
        <Field label={t('Description')}><textarea name="description" maxLength={4000} defaultValue={p.description ?? ''} /></Field>
        <Field label={t('Locality')}><input name="locality" maxLength={120} defaultValue={p.locality ?? ''} /></Field>
        <Field label={t('Visibility')}><select name="visibility" defaultValue={p.visibility}><option value="PUBLIC">{label('PUBLIC')}</option><option value="PRIVATE">{label('PRIVATE')}</option></select></Field>
        <Field label={t('Tree target')}><input name="targetTrees" type="number" min="0" defaultValue={p.targetTrees ?? ''} /></Field>
      </Form>
    </details>
  );
}

interface BusinessFields { id: string; kind: string; name: string; description: string; locality: string | null; contactPhone: string | null }

export function BusinessEdit({ business: b, done }: { business: BusinessFields; done: () => void }) {
  return (
    <details><summary>{t('Edit business')}</summary>
      <p className="muted">{t('Changing the name or description sends the business for approval again.')}</p>
      <Form submit={t('Save')} reset={false} onSubmit={async (v) => {
        await api(`/market/businesses/${b.id}`, 'PUT', { kind: b.kind, name: v.name, description: v.description, locality: text(v.locality), contactPhone: text(v.contactPhone) });
        done();
      }}>
        <Field label={t('Name')}><input name="name" required maxLength={120} defaultValue={b.name} /></Field>
        <Field label={t('Description')}><textarea name="description" required maxLength={2000} defaultValue={b.description} /></Field>
        <Field label={t('Locality')}><input name="locality" maxLength={120} defaultValue={b.locality ?? ''} /></Field>
        <Field label={t('Phone')}><input name="contactPhone" maxLength={30} defaultValue={b.contactPhone ?? ''} /></Field>
      </Form>
      <SellerReplies businessId={b.id} />
    </details>
  );
}

function SellerReplies({ businessId }: { businessId: string }) {
  const list = useLoad(() => api<{ id: string; rating: number; body: string | null; sellerReply: string | null }[]>(`/market/businesses/${businessId}/reviews`), [businessId]);
  return (
    <ul className="list">{list.data?.map((r) => <li key={r.id}><div>★ {r.rating} {r.body}<small>{r.sellerReply}</small></div>
      <button className="ghost" onClick={() => { const reply = prompt(t('Your reply'), r.sellerReply ?? ''); if (reply !== null) api(`/market/reviews/${r.id}/reply`, 'PUT', { reply }).then(list.reload).catch(fail); }}>{t('Reply')}</button></li>)}</ul>
  );
}

export function ExpenseShares({ groupId, version }: { groupId: string; version: number }) {
  const list = useLoad(() => api<{ userId: string; name: string; paid: number; balance: number; currency: string }[]>(`/groups/${groupId}/expenses/shares`), [groupId, version]);
  if (!list.data?.length) return null;
  return (
    <details><summary>{t('Who owes what')}</summary>
      <p className="muted">{t('Shared equally between current members. Settle up between yourselves.')}</p>
      <ul>{list.data.map((s) => <li key={s.userId + s.currency}>{s.name}: {s.balance >= 0 ? t('is owed') : t('owes')} {s.currency} {Math.abs(s.balance)}</li>)}</ul>
    </details>
  );
}

export function CommunityImpact() {
  const s = useLoad(() => api<{ projects: number; trees_registered: number; volunteer_attendances: number; volunteer_hours: number; checked_claims: number; basis: string }>('/impact/community'), []);
  if (!s.data) return null;
  const d = s.data;
  return (
    <section><h2>{t('Across public projects')}</h2>
      <ul><li>{t('Projects')}: {d.projects}</li><li>{t('Trees registered')}: {d.trees_registered}</li><li>{t('Volunteer attendances')}: {d.volunteer_attendances}</li><li>{t('Volunteer hours')}: {d.volunteer_hours}</li><li>{t('Checked claims')}: {d.checked_claims}</li></ul>
      <small className="muted">{d.basis}</small>
    </section>
  );
}
