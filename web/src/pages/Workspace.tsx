import { ExpenseShares } from './Open';
import { Attachment } from './Social';
import { api } from '../api';
import { Empty, Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t as tr } from '../i18n';

interface Data {
  proposals: { id: string; title: string; details: string; spaceDescription: string | null; estimatedBudget: number | null; currency: string; status: string; approvedByName: string | null; approvedOn: string | null; inFavour: number; against: number; myVote: boolean | null }[];
  tasks: { id: string; title: string; dueOn: string | null; assigneeName: string | null; status: string }[];
  events: { id: string; title: string; startsAt: string; meetingPoint: string | null; safetyNotes: string | null; attending: number; going: boolean }[];
  expenses: { id: string; paidByName: string | null; spentOn: string; description: string; amount: number; currency: string }[];
  items: { id: string; ownerName: string; name: string; category: string; borrowerName: string | null }[];
}

export function Workspace({ groupId, canDecide }: { groupId: string; canDecide: boolean }) {
  const base = `/groups/${groupId}`;
  const { data, error, reload } = useLoad(() => api<Data>(`${base}/workspace`), [groupId]);
  const send = (path: string, method: string, body?: unknown) => api(base + path, method, body).then(reload);
  const tap = (path: string, method: string, body?: unknown) => send(path, method, body).catch((e: Error) => alert(e.message));
  return (
    <State data={data} error={error}>{() => {
      const d = data!;
      return (
        <>
          <section><h2>{tr('Garden proposals')}</h2>
            {!d.proposals.length && <Empty title={tr('No proposals yet')} />}
            {d.proposals.map((p) => (
              <article key={p.id} className="card post">
                <h3>{p.title}</h3>
                <small>{label(p.status)}{p.estimatedBudget != null && ` · about ${p.currency} ${p.estimatedBudget}`}{p.approvedByName && ` · approval recorded from ${p.approvedByName} on ${p.approvedOn}`}</small>
                <p className="pre">{p.details}</p>
                <Attachment path={`/groups/${groupId}/proposals/${p.id}/photo`} canAdd />
                {p.spaceDescription && <small>{tr('Space:')}{' '}{p.spaceDescription}</small>}
                <div className="actions">
                  <span>{p.inFavour}{' '}{tr('for,')}{' '}{p.against}{' '}{tr('against')}</span>
                  {p.status === 'OPEN' && [true, false].map((v) => <button key={String(v)} className={p.myVote === v ? '' : 'ghost'} aria-pressed={p.myVote === v} onClick={() => tap(`/proposals/${p.id}/vote`, 'PUT', { inFavour: v })}>{v ? 'Support' : 'Oppose'}</button>)}
                </div>
                {canDecide && p.status === 'OPEN' && <details><summary>{tr('Record the owner or association\'s decision')}</summary>
                  <Form submit="Record decision" onSubmit={(v) => send(`/proposals/${p.id}/decision`, 'PUT', { status: v.status, approvedByName: text(v.approvedByName), approvedOn: v.approvedOn || null, approvalReference: text(v.approvalReference) })}>
                    <Field label={tr('Decision')}><select name="status"><Options values={['APPROVED', 'DECLINED']} /></select></Field>
                    <Field label={tr('Who decided')}><input name="approvedByName" /></Field>
                    <Field label={tr('Date')}><input name="approvedOn" type="date" defaultValue={today()} /></Field>
                    <Field label={tr('Reference, such as minutes number')}><input name="approvalReference" /></Field>
                  </Form></details>}
              </article>
            ))}
            <details><summary>{tr('Propose a garden')}</summary>
              <Form submit="Submit proposal" onSubmit={(v) => send('/proposals', 'POST', { title: v.title, details: v.details, spaceDescription: text(v.spaceDescription), estimatedBudget: num(v.estimatedBudget) })}>
                <Field label={tr('Title')}><input name="title" required /></Field>
                <Field label={tr('Idea')}><textarea name="details" required /></Field>
                <Field label={tr('Which common space?')}><input name="spaceDescription" /></Field>
                <Field label={tr('Estimated budget')}><input name="estimatedBudget" type="number" min="0" /></Field>
              </Form>
            </details>
          </section>
          <section><h2>{tr('Task board')}</h2>
            <ul className="list">{d.tasks.map((t) => <li key={t.id}><div><strong className={t.status === 'DONE' ? 'done' : ''}>{t.title}</strong><small>{label(t.status)}{t.assigneeName && ` · ${t.assigneeName}`}{t.dueOn && ` · due ${date(t.dueOn)}`}</small></div>
              <div className="actions">{t.status === 'TODO' && <button className="ghost" onClick={() => tap(`/tasks/${t.id}`, 'PUT', { status: 'DOING', assignToMe: true })}>{tr('I\'ll do it')}</button>}
                {t.status !== 'DONE' && <button onClick={() => tap(`/tasks/${t.id}`, 'PUT', { status: 'DONE', assignToMe: false })}>{tr('Done')}</button>}</div></li>)}</ul>
            <Form submit={tr('Add task')} onSubmit={(v) => send('/tasks', 'POST', { title: v.title, dueOn: v.dueOn || null })}>
              <div className="grid2"><Field label={tr('Task')}><input name="title" required /></Field><Field label={tr('Due')}><input name="dueOn" type="date" /></Field></div>
            </Form>
          </section>
          <section><h2>{tr('Gardening days')}</h2>
            <ul className="list">{d.events.map((e) => <li key={e.id}><div><strong>{e.title}</strong><small>{new Date(e.startsAt).toLocaleString()} · {e.meetingPoint} · {e.attending}{' '}{tr('going')}</small>{e.safetyNotes && <small className="advice">{e.safetyNotes}</small>}</div>
              <button className={e.going ? '' : 'ghost'} aria-pressed={e.going} onClick={() => tap(`/events/${e.id}/rsvp?going=${!e.going}`, 'PUT')}>{e.going ? 'Going' : 'Join'}</button></li>)}</ul>
            <details><summary>{tr('Schedule an activity')}</summary>
              <Form submit="Schedule" onSubmit={(v) => send('/events', 'POST', { title: v.title, startsAt: new Date(v.startsAt).toISOString(), meetingPoint: text(v.meetingPoint), safetyNotes: text(v.safetyNotes) })}>
                <Field label={tr('Title')}><input name="title" required /></Field>
                <Field label={tr('When')}><input name="startsAt" type="datetime-local" required /></Field>
                <Field label={tr('Meeting point')}><input name="meetingPoint" /></Field>
                <Field label={tr('Safety notes')}><textarea name="safetyNotes" /></Field>
              </Form>
            </details>
          </section>
          <section><h2>{tr('Shared expenses')}</h2>
            <ExpenseShares groupId={groupId} version={d.expenses.length} />
            <ul className="list">{d.expenses.map((x) => <li key={x.id}><small>{date(x.spentOn)} · {x.paidByName ?? 'Former member'}{' '}{tr('paid')}{' '}{x.currency} {x.amount}{' '}{tr('for')}{' '}{x.description}</small></li>)}</ul>
            <details><summary>{tr('Record what you paid')}</summary>
              <Form submit="Save expense" onSubmit={(v) => send('/expenses', 'POST', { spentOn: v.spentOn, description: v.description, amount: num(v.amount) })}>
                <div className="grid2"><Field label={tr('Date')}><input name="spentOn" type="date" defaultValue={today()} required /></Field><Field label={tr('For')}><input name="description" required /></Field><Field label={tr('Amount')}><input name="amount" type="number" min="0.01" step="0.01" required /></Field></div>
              </Form>
            </details>
          </section>
          <section><h2>{tr('Tool and seed shelf')}</h2>
            <ul className="list">{d.items.map((i) => <li key={i.id}><div><strong>{i.name}</strong><small>{label(i.category)}{' '}{tr('from')}{' '}{i.ownerName}{i.borrowerName && ` · with ${i.borrowerName}`}</small></div>
              <div className="actions"><button className="ghost" onClick={() => tap(`/items/${i.id}/borrow?borrow=${!i.borrowerName}`, 'PUT')}>{i.borrowerName ? 'Mark returned' : 'Borrow'}</button>
                <button className="link" onClick={() => tap(`/items/${i.id}`, 'DELETE')}>{tr('Remove')}</button></div></li>)}</ul>
            <Form submit="Offer item" onSubmit={(v) => send('/items', 'POST', v)}>
              <div className="grid2"><Field label={tr('Item')}><input name="name" required /></Field><Field label={tr('Kind')}><select name="category"><Options values={['TOOL', 'SEED', 'PLANT', 'COMPOST', 'OTHER']} /></select></Field></div>
            </Form>
          </section>
        </>
      );
    }}</State>
  );
}
