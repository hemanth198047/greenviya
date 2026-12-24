import { useState } from 'react';
import { api } from '../api';
import { Field, Form, Options, State, date, label, num, text, today, useLoad } from '../ui';
import { t } from '../i18n';

const ECOSYSTEMS = ['DEGRADED', 'FARMLAND', 'URBAN', 'SCRUB', 'NATURAL_FOREST', 'GRASSLAND', 'WETLAND', 'OTHER'];
const PERMISSIONS = ['OWNED', 'GRANTED', 'PENDING', 'UNKNOWN'];
const fail = (e: Error) => alert(e.message);

interface Assessment { ecosystem: string | null; landHistory: string | null; existingVegetation: string | null; threats: string | null; annualRainfallMm: number | null; permission: string | null; permissionReference: string | null }
interface Review { id: string; status: string; justification: string; reviewer: string | null; reviewerField: string | null; reviewerNotes: string | null; createdAt: string }
interface Detail { assessment: Assessment; needsReview: boolean; warnings: string[]; reviews: Review[] }

/** Site assessment, safeguards, expert review and native species suggestions. */
export function Safeguards({ base, manage }: { base: string; manage: boolean }) {
  const d = useLoad(() => api<Detail>(`${base}/assessment`), [base]);
  const [region, setRegion] = useState('');
  const [found, setFound] = useState<{ note: string; species: { id: string; commonName: string; scientificName: string; nativeRange: string }[] }>();
  return (
    <div>
      <h4>{t('Site assessment and safeguards')}</h4>
      <State data={d.data} error={d.error}>{() => {
        const { assessment: a, warnings, needsReview, reviews } = d.data!;
        const approved = reviews.some((r) => r.status === 'APPROVED');
        return (
          <>
            {warnings.map((w) => <p key={w} className="advice" role="note">{w}</p>)}
            {needsReview && <p className="banner">{approved ? t('An independent expert has approved planting here.') : t('Planting here needs approval from an independent expert.')}</p>}
            {reviews.map((r) => <p key={r.id} className="muted">{label(r.status)} · {date(r.createdAt)}{r.reviewer ? ` · ${r.reviewer} (${r.reviewerField ?? ''})` : ''}{r.reviewerNotes ? ` · ${r.reviewerNotes}` : ''}</p>)}
            {manage && <Form key={JSON.stringify(a)} reset={false} submit={t('Save assessment')} onSubmit={async (v) => {
              await api(`${base}/assessment`, 'PUT', { ecosystem: v.ecosystem, permission: v.permission, permissionReference: text(v.permissionReference), landHistory: text(v.landHistory), existingVegetation: text(v.existingVegetation), threats: text(v.threats), annualRainfallMm: num(v.annualRainfallMm) });
              d.reload();
            }}>
              <div className="grid2">
                <Field label={t('What is on the land now')}><select name="ecosystem" required defaultValue={a.ecosystem ?? ''}><option value="" disabled>{t('Choose')}</option><Options values={ECOSYSTEMS} /></select></Field>
                <Field label={t('Permission')}><select name="permission" required defaultValue={a.permission ?? 'UNKNOWN'}><Options values={PERMISSIONS} /></select></Field>
                <Field label={t('Permission reference')}><input name="permissionReference" maxLength={200} defaultValue={a.permissionReference ?? ''} /></Field>
                <Field label={t('Yearly rainfall (mm)')}><input name="annualRainfallMm" type="number" min={0} max={12000} defaultValue={a.annualRainfallMm ?? ''} /></Field>
              </div>
              <Field label={t('Land use history')}><textarea name="landHistory" maxLength={1000} defaultValue={a.landHistory ?? ''} /></Field>
              <Field label={t('Existing vegetation')}><textarea name="existingVegetation" maxLength={1000} defaultValue={a.existingVegetation ?? ''} /></Field>
              <Field label={t('Threats (grazing, fire, invasive plants)')}><textarea name="threats" maxLength={1000} defaultValue={a.threats ?? ''} /></Field>
            </Form>}
            {manage && a.ecosystem && !approved && !reviews.some((r) => r.status === 'REQUESTED') && <Form submit={t('Ask for expert review')} onSubmit={async (v) => { await api(`${base}/reviews`, 'POST', v); d.reload(); }}>
              <Field label={t('Why is planting right for this land?')}><textarea name="justification" required maxLength={2000} /></Field>
            </Form>}
            <Field label={t('Region for native species, such as India')}><input value={region} onChange={(e) => setRegion(e.target.value)} maxLength={60} /></Field>
            <button type="button" className="ghost" disabled={region.trim().length < 3} onClick={() => api<NonNullable<typeof found>>(`${base}/species-suggestions?region=${encodeURIComponent(region)}`).then(setFound).catch(fail)}>{t('Suggest native species')}</button>
            {found && <><p className="muted">{found.note}</p><ul>{found.species.map((s) => <li key={s.id}>{s.commonName} <em>{s.scientificName}</em> · {s.nativeRange}</li>)}</ul></>}
          </>
        );
      }}</State>
    </div>
  );
}

interface History { caretakerId: string | null; caretaker: string | null; replacesTag: string | null; replacedByTag: string | null; events: { eventType: string; doneOn: string; note: string | null; by: string | null }[] }

export function TreeCare({ projectId, treeId, dead, manage, onChange }: { projectId: string; treeId: string; dead: boolean; manage: boolean; onChange: () => void }) {
  const base = `/projects/${projectId}/trees/${treeId}`;
  const h = useLoad(() => api<History>(`${base}/history`), [base]);
  const people = useLoad(() => (manage ? api<{ userId: string; displayName: string }[]>(`/projects/${projectId}/people`) : Promise.resolve([])), [projectId]);
  return (
    <State data={h.data} error={h.error}>{() => (
      <div>
        <p className="muted">{h.data!.caretaker ? `${t('Caretaker:')} ${h.data!.caretaker}` : t('No caretaker yet')}{h.data!.replacesTag ? ` · ${t('Replaces')} ${h.data!.replacesTag}` : ''}{h.data!.replacedByTag ? ` · ${t('Replaced by')} ${h.data!.replacedByTag}` : ''}</p>
        {manage && <Field label={t('Caretaker')}><select value={h.data!.caretakerId ?? ''} onChange={(e) => api(`${base}/caretaker`, 'PUT', { userId: e.target.value || null }).then(h.reload).catch(fail)}>
          <option value="">{t('Not set')}</option>{people.data?.map((p) => <option key={p.userId} value={p.userId}>{p.displayName}</option>)}
        </select></Field>}
        <ul>{h.data!.events.map((e, i) => <li key={i}>{date(e.doneOn)} · {label(e.eventType)}{e.note ? ` · ${e.note}` : ''}</li>)}</ul>
        <Form submit={t('Record care')} onSubmit={async (v) => { await api(`${base}/events`, 'POST', { eventType: v.eventType, doneOn: v.doneOn, note: text(v.note) }); h.reload(); }}>
          <div className="grid2">
            <Field label={t('Care')}><select name="eventType"><Options values={['WATERED', 'MULCHED', 'FERTILIZED', 'PROTECTED', 'PRUNED', 'PEST_TREATED', 'OTHER']} /></select></Field>
            <Field label={t('Date')}><input name="doneOn" type="date" max={today()} defaultValue={today()} required /></Field>
          </div>
          <Field label={t('Notes')}><input name="note" maxLength={500} /></Field>
        </Form>
        {manage && dead && !h.data!.replacedByTag && <Form submit={t('Plant a replacement')} onSubmit={async (v) => { await api(`${base}/replacement`, 'POST', { plantedOn: v.plantedOn, speciesName: text(v.speciesName) }); h.reload(); onChange(); }}>
          <div className="grid2">
            <Field label={t('Planted on')}><input name="plantedOn" type="date" max={today()} defaultValue={today()} required /></Field>
            <Field label={t('Species, if different')}><input name="speciesName" maxLength={120} /></Field>
          </div>
        </Form>}
      </div>
    )}</State>
  );
}

interface Period { days: number; cohort: number; alive: number; lost: number; notChecked: number; survivalPercent: number | null }
type Stages = Record<'pledged' | 'purchased' | 'planted' | 'verified' | 'surviving' | 'lost' | 'replaced', number>;

async function downloadReport(periods: Period[]) {
  const csv = 'days_after_planting,trees_old_enough,alive,lost,not_checked,survival_percent_of_checked\n'
    + periods.map((p) => [p.days, p.cohort, p.alive, p.lost, p.notChecked, p.survivalPercent ?? ''].join(',')).join('\n');
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = 'survival.csv';
  a.click();
  URL.revokeObjectURL(url);
}

export function Survival({ projectId, manage, version }: { projectId: string; manage: boolean; version: number }) {
  const periods = useLoad(() => api<Period[]>(`/projects/${projectId}/survival`), [projectId, version]);
  const stages = useLoad(() => api<Stages>(`/projects/${projectId}/stages`), [projectId, version]);
  return (
    <div>
      <State data={stages.data} error={stages.error}>{() => (
        <div className="stats">{(['pledged', 'purchased', 'planted', 'verified', 'surviving', 'lost', 'replaced'] as const).map((k) => (
          <div key={k}><strong>{stages.data![k]}</strong><small>{label(k.toUpperCase())}</small></div>
        ))}</div>
      )}</State>
      <p className="muted">{t('Verified means a second person found the tree alive at its latest check. Replacements are counted as new trees.')}</p>
      {manage && <Form submit={t('Record pledge or purchase')} onSubmit={async (v) => { await api(`/projects/${projectId}/ledger`, 'POST', { stage: v.stage, quantity: Number(v.quantity), recordedOn: v.recordedOn, source: v.source }); stages.reload(); }}>
        <div className="grid2">
          <Field label={t('Stage')}><select name="stage"><Options values={['PLEDGED', 'PURCHASED']} /></select></Field>
          <Field label={t('How many')}><input name="quantity" type="number" min={1} required /></Field>
          <Field label={t('Date')}><input name="recordedOn" type="date" max={today()} defaultValue={today()} required /></Field>
          <Field label={t('Who or where from')}><input name="source" required maxLength={200} /></Field>
        </div>
      </Form>}
      <h3>{t('Survival report')}</h3>
      <State data={periods.data} error={periods.error}>{() => <>
        <table><thead><tr><th>{t('Days after planting')}</th><th>{t('Old enough')}</th><th>{t('Alive')}</th><th>{t('Lost')}</th><th>{t('Not checked')}</th><th>{t('Survival of checked')}</th></tr></thead>
          <tbody>{periods.data!.map((p) => <tr key={p.days}><td>{p.days}</td><td>{p.cohort}</td><td>{p.alive}</td><td>{p.lost}</td><td>{p.notChecked}</td><td>{p.survivalPercent == null ? '–' : `${p.survivalPercent}%`}</td></tr>)}</tbody></table>
        <button type="button" className="ghost" onClick={() => downloadReport(periods.data!)}>{t('Download CSV')}</button>
      </>}</State>
    </div>
  );
}

interface Board { milestones: { id: string; title: string; dueOn: string | null; dependsOn: string | null; completedOn: string | null }[]; risks: { id: string; title: string; likelihood: string; impact: string; mitigation: string | null; closed: boolean }[] }

export function PlanBoard({ projectId, manage }: { projectId: string; manage: boolean }) {
  const base = `/projects/${projectId}`;
  const b = useLoad(() => api<Board>(`${base}/plan-board`), [projectId]);
  const levels = ['LOW', 'MEDIUM', 'HIGH'];
  return (
    <section>
      <h2>{t('Milestones and risks')}</h2>
      <State data={b.data} error={b.error}>{() => <>
        {manage && !b.data!.milestones.length && <Form submit={t('Start from a template')} onSubmit={async (v) => { await api(`${base}/template`, 'POST', v); b.reload(); }}>
          <Field label={t('Template')}><select name="template"><Options values={['TREE_PLANTING', 'COMMUNITY_GARDEN', 'CLEANUP']} /></select></Field>
        </Form>}
        <ul className="list">{b.data!.milestones.map((m) => {
          const before = b.data!.milestones.find((x) => x.id === m.dependsOn);
          return <li key={m.id}><div><span className={m.completedOn ? 'done' : ''}>{m.title}</span><small>{m.dueOn ? `${t('Due')} ${date(m.dueOn)}` : ''}{before && !before.completedOn ? ` · ${t('After')}: ${before.title}` : ''}</small></div>
            {manage && !m.completedOn && <button className="ghost" onClick={() => api(`${base}/milestones/${m.id}/complete`, 'POST').then(b.reload).catch(fail)}>{t('Done')}</button>}</li>;
        })}</ul>
        {manage && <Form submit={t('Add milestone')} onSubmit={async (v) => { await api(`${base}/milestones`, 'POST', { title: v.title, dueOn: v.dueOn || null, dependsOn: v.dependsOn || null }); b.reload(); }}>
          <div className="grid2">
            <Field label={t('Milestone')}><input name="title" required maxLength={160} /></Field>
            <Field label={t('Due')}><input name="dueOn" type="date" /></Field>
            <Field label={t('Depends on')}><select name="dependsOn"><option value="">{t('Nothing')}</option>{b.data!.milestones.map((m) => <option key={m.id} value={m.id}>{m.title}</option>)}</select></Field>
          </div>
        </Form>}
        <h3>{t('Risks')}</h3>
        <ul className="list">{b.data!.risks.map((r) => <li key={r.id}><div><span className={r.closed ? 'done' : ''}>{r.title}</span><small>{t('Likelihood')}: {label(r.likelihood)} · {t('Impact')}: {label(r.impact)}{r.mitigation ? ` · ${r.mitigation}` : ''}</small></div>
          {manage && !r.closed && <button className="ghost" onClick={() => api(`${base}/risks/${r.id}/close`, 'POST').then(b.reload).catch(fail)}>{t('Close')}</button>}</li>)}</ul>
        {manage && <Form submit={t('Add risk')} onSubmit={async (v) => { await api(`${base}/risks`, 'POST', { title: v.title, likelihood: v.likelihood, impact: v.impact, mitigation: text(v.mitigation) }); b.reload(); }}>
          <div className="grid2">
            <Field label={t('Risk')}><input name="title" required maxLength={160} /></Field>
            <Field label={t('Likelihood')}><select name="likelihood"><Options values={levels} /></select></Field>
            <Field label={t('Impact')}><select name="impact"><Options values={levels} /></select></Field>
            <Field label={t('What will reduce it')}><input name="mitigation" maxLength={500} /></Field>
          </div>
        </Form>}
      </>}</State>
    </section>
  );
}

interface Job { id: string; title: string; equipment: string | null; assigneeId: string | null; assignee: string | null; done: boolean }

export function Jobs({ activityId, manage }: { activityId: string; manage: boolean }) {
  const base = `/activities/${activityId}/jobs`;
  const me = useLoad(() => api<{ id: string }>('/me/id'), []);
  const jobs = useLoad(() => api<Job[]>(base), [activityId]);
  const who = useLoad(() => (manage ? api<{ userId: string; skills: string; availability: string; locality: string }[]>(`/activities/${activityId}/volunteer-profiles`) : Promise.resolve([])), [activityId]);
  const take = (j: Job, userId: string | null) => api(`${base}/${j.id}/assignee`, 'PUT', { userId }).then(jobs.reload).catch(fail);
  return (
    <State data={jobs.data} error={jobs.error}>{() => (
      <div>
        <ul className="list">{jobs.data!.map((j) => <li key={j.id}><div><span className={j.done ? 'done' : ''}>{j.title}</span><small>{[j.equipment, j.assignee].filter(Boolean).join(' · ')}</small></div>
          {!j.done && <span className="actions">
            {!j.assigneeId && <button className="ghost" onClick={() => take(j, me.data!.id)}>{t("I'll do it")}</button>}
            {j.assigneeId === me.data?.id && <button className="link" onClick={() => take(j, null)}>{t('Give it up')}</button>}
            {(manage || j.assigneeId === me.data?.id) && <button className="ghost" onClick={() => api(`${base}/${j.id}/done`, 'POST').then(jobs.reload).catch(fail)}>{t('Done')}</button>}
          </span>}</li>)}</ul>
        {who.data?.map((w) => <small key={w.userId}>{[w.skills, w.availability, w.locality].filter(Boolean).join(' · ')}</small>)}
        {manage && <Form submit={t('Add job')} onSubmit={async (v) => { await api(base, 'POST', { title: v.title, equipment: text(v.equipment) }); jobs.reload(); }}>
          <div className="grid2">
            <Field label={t('Job')}><input name="title" required maxLength={160} /></Field>
            <Field label={t('Equipment needed')}><input name="equipment" maxLength={300} /></Field>
          </div>
        </Form>}
      </div>
    )}</State>
  );
}

export function VolunteerProfile() {
  const p = useLoad(() => api<{ skills: string; availability: string; locality: string }>('/volunteer-profile'), []);
  return (
    <section>
      <h2>{t('My skills and availability')}</h2>
      <p className="muted">{t('Managers of activities you sign up for can see this.')}</p>
      <State data={p.data} error={p.error}>{() => <Form key={JSON.stringify(p.data)} reset={false} submit={t('Save')} onSubmit={async (v) => { await api('/volunteer-profile', 'PUT', v); p.reload(); }}>
        <Field label={t('Skills')}><input name="skills" maxLength={300} defaultValue={p.data!.skills} /></Field>
        <Field label={t('When you are free')}><input name="availability" maxLength={300} defaultValue={p.data!.availability} /></Field>
        <Field label={t('Area you can travel to')}><input name="locality" maxLength={120} defaultValue={p.data!.locality} /></Field>
      </Form>}</State>
    </section>
  );
}

interface Pending { id: string; project: string; site: string; ecosystem: string; areaSqm: number; annualRainfallMm: number | null; landHistory: string | null; existingVegetation: string | null; threats: string | null; justification: string; plans: string | null }

export function ReviewsPage() {
  const list = useLoad(() => api<Pending[]>('/reviews/pending'), []);
  return (
    <>
      <h1>{t('Expert review')}</h1>
      <Questions />
      <State data={list.data} error={list.error}>{() => !list.data!.length ? <p className="muted">{t('Nothing is waiting for review.')}</p> : <>{list.data!.map((r) => (
        <article key={r.id} className="card">
          <h3>{r.project}: {r.site}</h3>
          <small>{label(r.ecosystem)} · {r.areaSqm.toLocaleString()} m²{r.annualRainfallMm != null ? ` · ${r.annualRainfallMm} mm` : ''}</small>
          {[r.landHistory, r.existingVegetation, r.threats, r.plans].filter(Boolean).map((x) => <p key={x}>{x}</p>)}
          <p><strong>{t('Why')}:</strong> {r.justification}</p>
          <Form submit={t('Send decision')} onSubmit={async (v) => { await api(`/reviews/${r.id}/decision`, 'POST', { approve: v.approve === 'yes', notes: v.notes }); list.reload(); }}>
            <Field label={t('Decision')}><select name="approve"><option value="no">{t('Reject')}</option><option value="yes">{t('Approve')}</option></select></Field>
            <Field label={t('Reasons and conditions')}><textarea name="notes" required maxLength={2000} /></Field>
          </Form>
        </article>
      ))}</>}</State>
    </>
  );
}

function Questions() {
  const list = useLoad(() => api<{ id: string; question: string; species: string; containerLitres: number | null; sunlight: string }[]>('/consultations/open'), []);
  return (
    <section>
      <h2>{t('Plant questions')}</h2>
      {list.data && !list.data.length && <p className="muted">{t('Nothing is waiting for review.')}</p>}
      {list.data?.map((q) => <article key={q.id} className="card">
        <small>{q.species} · {label(q.sunlight)}{q.containerLitres ? ` · ${q.containerLitres} L` : ''}</small>
        <p>{q.question}</p>
        <Form submit={t('Send answer')} onSubmit={async (v) => { await api(`/consultations/${q.id}/answer`, 'POST', v); list.reload(); }}>
          <Field label={t('Answer')}><textarea name="answer" required maxLength={4000} /></Field>
        </Form>
      </article>)}
    </section>
  );
}

export function Experts() {
  const list = useLoad(() => api<{ id: string; displayName: string; email: string; expertField: string }[]>('/admin/experts'), []);
  return (
    <section>
      <h2>{t('Experts')}</h2>
      <p className="muted">{t('Check the qualification yourself before adding someone. Leave the field empty to remove the role.')}</p>
      <State data={list.data} error={list.error}>{() => <ul className="list">{list.data!.map((e) => <li key={e.id}><span>{e.displayName} · {e.email}</span><span className="muted">{e.expertField}</span></li>)}</ul>}</State>
      <Form submit={t('Save')} onSubmit={async (v) => { await api('/admin/experts', 'PUT', v); list.reload(); }}>
        <div className="grid2">
          <Field label={t('Email')}><input name="email" type="email" required /></Field>
          <Field label={t('Field of expertise')}><input name="field" maxLength={120} /></Field>
        </div>
      </Form>
    </section>
  );
}
