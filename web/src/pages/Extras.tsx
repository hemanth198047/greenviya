import { Fragment } from 'react';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api';
import { prepareImage } from '../image';
import { Field, Form, Options, State, label, num, text, useLoad } from '../ui';
import { THEMES, setTheme, theme, type Theme } from '../theme';
import { t } from '../i18n';
import { AuthImage } from './Knowledge';

const fail = (e: Error) => alert(e.message);

export function ThemeChoice() {
  const [v, setV] = useState(theme());
  return <Field label={t('Theme')}><select value={v} onChange={(e) => { setTheme(e.target.value as Theme); setV(e.target.value as Theme); }}>
    {THEMES.map((x) => <option key={x} value={x}>{x === 'contrast' ? t('High contrast') : label(x.toUpperCase())}</option>)}</select></Field>;
}

function ReadPhoto({ id }: { id: string }) {
  const [r, setR] = useState<{ sunlight: string | null; observations: string[]; ideas: string[] }>();
  const [saved, setSaved] = useState(false);
  return <>
    <button className="ghost" onClick={() => api<typeof r>(`/me/space/photos/${id}/read`, 'POST').then(setR).catch(fail)}>{t('What can AI see here?')}</button>
    {r && <><ul>{[...r.observations, ...r.ideas].map((x) => <li key={x}>{x}</li>)}</ul>
      {r.sunlight && <button disabled={saved} onClick={() => api('/me/space/light', 'PUT', { sunlight: r.sunlight }).then(() => setSaved(true)).catch(fail)}>{saved ? t('Saved') : `${t('Use this light level')}: ${label(r.sunlight)}`}</button>}
      <small className="muted">{t('AI advice; check important points.')}</small></>}
  </>;
}

export function SpaceSection() {
  const s = useLoad(() => api<{ climate: string | null; existingPlants: string | null; photos: string[] }>('/me/space'), []);
  return (
    <section><h2>{t('Your space, in more detail')}</h2>
      <State data={s.data} error={s.error}>{() => <>
        <Form submit={t('Save')} reset={false} onSubmit={async (v) => { await api('/me/space', 'PUT', { climate: v.climate || null, existingPlants: text(v.existingPlants) }); s.reload(); }}>
          <Field label={t('Local climate')}><select name="climate" defaultValue={s.data!.climate ?? ''}><option value="">{t('Not sure')}</option><Options values={['TROPICAL', 'DRY', 'TEMPERATE', 'CONTINENTAL', 'HIGHLAND']} /></select></Field>
          <Field label={t('Plants you already have')}><textarea name="existingPlants" maxLength={1000} defaultValue={s.data!.existingPlants ?? ''} /></Field>
        </Form>
        <div className="cards">{s.data!.photos.map((id) => <figure key={id} className="card"><AuthImage path={`/me/space/photos/${id}`} alt={t('Your space')} />
          <button className="link" onClick={() => api(`/me/space/photos/${id}`, 'DELETE').then(s.reload).catch(fail)}>{t('Delete')}</button><ReadPhoto id={id} /></figure>)}</div>
        <Field label={t('Add a photo of your space (up to five)')}><input type="file" accept="image/*" onChange={async (e) => {
          const file = e.target.files?.[0];
          if (file) await api('/me/space/photos', 'POST', await prepareImage(file)).then(s.reload).catch(fail);
          e.target.value = '';
        }} /></Field>
      </>}</State>
    </section>
  );
}

interface Item { id: string; title: string; detail: string }

const FOR_YOU: [RegExp, string, [string, string][]][] = [
  [/child|kid|parent|teacher/i, 'For families and teachers', [['/kids', 'Green Kids'], ['/learn', 'Courses']]],
  [/organi|company|csr|school|society|apartment/i, 'For organisations', [['/organizations', 'Organisations'], ['/projects', 'Projects'], ['/volunteering', 'Volunteering']]],
  [/nursery|landscap|professional|consult|farmer/i, 'For professionals', [['/selling', 'Sell or offer services'], ['/market', 'Marketplace']]],
];

export function HomeExtras() {
  const feed = useLoad(() => api<{ community: Item[]; projects: Item[]; learning: Item[] }>('/home/feed'), []);
  const personas = useLoad(() => api<{ personas: string }>('/me'), []).data?.personas ?? '';
  const block = (title: string, to: string, items?: Item[]) => !!items?.length && <section><h2>{title}</h2>
    <ul className="list">{items.map((i) => <li key={to + i.id + i.detail}><div><Link to={`${to}/${i.id}`}>{i.title}</Link><small>{i.detail}</small></div></li>)}</ul></section>;
  return (
    <>
      {FOR_YOU.filter(([test]) => test.test(personas)).map(([, title, links]) => <section key={title}><h2>{t(title)}</h2>
        <div className="actions">{links.map(([to, name]) => <Link key={to} className="button" to={to}>{t(name)}</Link>)}</div></section>)}
      {[
        { key: 'community', weight: 2, node: block(t('From your groups'), '/community', feed.data?.community) },
        { key: 'projects', weight: /organi|company|csr|school|society|apartment/i.test(personas) ? 0 : 3, node: block(t('Projects to join'), '/projects', feed.data?.projects) },
        { key: 'learning', weight: /child|kid|parent|teacher/i.test(personas) ? 0 : 4, node: block(t('Carry on learning'), '/learn', feed.data?.learning) },
      ].sort((a, b) => a.weight - b.weight).map((x) => <Fragment key={x.key}>{x.node}</Fragment>)}
    </>
  );
}

export function PathList() {
  const paths = useLoad(() => api<{ id: string; title: string; summary: string; courses: { id: string; title: string; finished: boolean }[] }[]>('/academy/paths'), []);
  if (!paths.data?.length) return null;
  return <section><h2>{t('Learning paths')}</h2>{paths.data.map((p) => <article key={p.id} className="card"><h3>{p.title}</h3><p>{p.summary}</p>
    <ol>{p.courses.map((c) => <li key={c.id}><Link to={`/learn/${c.id}`}>{c.title}</Link>{c.finished ? ' ✓' : ''}</li>)}</ol></article>)}</section>;
}

export function Teaching({ courses, onChange }: { courses: { id: string; title: string }[]; onChange: () => void }) {
  const expert = useLoad(() => api<{ expert: boolean }>('/me/id'), []).data?.expert;
  const mine = useLoad(() => api<{ id: string; title: string; published: boolean }[]>('/academy/teaching'), []);
  if (!expert) return null;
  return (
    <section><h2>{t('Your teaching')}</h2>
      <ul className="list">{mine.data?.map((c) => <li key={c.id}><div><Link to={`/learn/${c.id}`}>{c.title}</Link><small>{c.published ? t('Published') : t('Draft')}</small></div>
        <button className="ghost" onClick={() => api(`/academy/courses/${c.id}/published`, 'PUT', !c.published).then(() => { mine.reload(); onChange(); }).catch(fail)}>{c.published ? t('Unpublish') : t('Publish')}</button></li>)}</ul>
      <details><summary>{t('New course')}</summary>
        <Form submit={t('Create draft')} onSubmit={async (v) => { await api('/academy/courses', 'POST', v); mine.reload(); onChange(); }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} /></Field>
          <Field label={t('Level')}><select name="level"><Options values={['BEGINNER', 'INTERMEDIATE', 'ADVANCED']} /></select></Field>
          <Field label={t('Summary')}><textarea name="summary" required maxLength={500} /></Field>
        </Form></details>
      <details><summary>{t('New learning path')}</summary>
        <Form submit={t('Create path')} onSubmit={async (v) => {
          await api('/academy/paths', 'POST', { title: v.title, summary: v.summary, courseIds: courses.map((c) => c.id).filter((id) => v[`c-${id}`] === 'on') });
          location.reload();
        }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} /></Field>
          <Field label={t('Summary')}><textarea name="summary" required maxLength={500} /></Field>
          {courses.map((c) => <label key={c.id} className="check"><input type="checkbox" name={`c-${c.id}`} /> {c.title}</label>)}
        </Form></details>
    </section>
  );
}

export function CourseWork({ courseId, onChange }: { courseId: string; onChange: () => void }) {
  const base = `/academy/courses/${courseId}`;
  const mine = useLoad(() => api<{ id: string }[]>('/academy/teaching'), []);
  const list = useLoad(() => api<{ id: string; title: string; instructions: string; body: string | null; feedback: string | null }[]>(`${base}/assignments`), [courseId]);
  const author = mine.data?.some((c) => c.id === courseId);
  return (
    <>
      {!!list.data?.length && <section><h2>{t('Assignments')}</h2>{list.data.map((a) => <article key={a.id} className="card">
        <h3>{a.title}</h3><p className="pre">{a.instructions}</p>
        {a.feedback && <p className="banner">{t('Feedback:')} {a.feedback}</p>}
        <Form submit={t('Send my work')} reset={false} onSubmit={async (v) => { await api(`/academy/assignments/${a.id}/submission`, 'PUT', v); list.reload(); }}>
          <Field label={t('Your work')}><textarea name="body" required maxLength={4000} defaultValue={a.body ?? ''} /></Field>
        </Form></article>)}</section>}
      {author && <Authoring base={base} onChange={() => { list.reload(); onChange(); }} />}
    </>
  );
}

function Authoring({ base, onChange }: { base: string; onChange: () => void }) {
  const sent = useLoad(() => api<{ assignmentId: string; title: string; userId: string; learner: string; body: string; feedback: string | null }[]>(`${base}/submissions`), [base]);
  return (
    <section><h2>{t('Edit your course')}</h2>
      <details><summary>{t('Add a lesson')}</summary>
        <Form submit={t('Add')} onSubmit={async (v) => { await api(`${base}/lessons`, 'POST', { title: v.title, body: v.body, videoUrl: text(v.videoUrl) }); onChange(); }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} /></Field>
          <Field label={t('Lesson text')}><textarea name="body" required maxLength={8000} rows={8} /></Field>
          <Field label={t('Video link (https), if any')}><input name="videoUrl" type="url" pattern="https://.*" /></Field>
        </Form></details>
      <details><summary>{t('Add a quiz question')}</summary>
        <Form submit={t('Add')} onSubmit={async (v) => {
          const options = [v.o0, v.o1, v.o2].filter((o) => o?.trim());
          await api(`${base}/questions`, 'POST', { question: v.question, options, correct: (num(v.correct) ?? 1) - 1 });
          onChange();
        }}>
          <Field label={t('Question')}><input name="question" required maxLength={300} /></Field>
          {[0, 1, 2].map((i) => <Field key={i} label={`${t('Answer')} ${i + 1}`}><input name={`o${i}`} required={i < 2} maxLength={150} /></Field>)}
          <Field label={t('Which answer is right (number)')}><input name="correct" type="number" min="1" max="3" defaultValue={1} required /></Field>
        </Form></details>
      <details><summary>{t('Add an assignment')}</summary>
        <Form submit={t('Add')} onSubmit={async (v) => { await api(`${base}/assignments`, 'POST', v); onChange(); }}>
          <Field label={t('Title')}><input name="title" required maxLength={120} /></Field>
          <Field label={t('Instructions')}><textarea name="instructions" required maxLength={2000} /></Field>
        </Form></details>
      <h3>{t('Work received')}</h3>
      {sent.data?.map((s) => <article key={s.assignmentId + s.userId} className="card"><small>{s.learner} · {s.title}</small><p className="pre">{s.body}</p>
        <Form submit={t('Send feedback')} reset={false} onSubmit={async (v) => { await api(`/academy/assignments/${s.assignmentId}/feedback/${s.userId}`, 'PUT', v); sent.reload(); }}>
          <Field label={t('Feedback:')}><textarea name="body" required maxLength={4000} defaultValue={s.feedback ?? ''} /></Field>
        </Form></article>)}
    </section>
  );
}

interface Health {
  acceptsCommands: boolean; quietAlertHours: number | null; quiet: boolean; readingsLastDay: number;
  rules: { id: string; metric: string; comparison: string; threshold: number; message: string }[];
  commands: { id: string; seconds: number; createdAt: string; deliveredAt: string | null; doneAt: string | null }[];
}

export function DeviceControl({ base, owner }: { base: string; owner: boolean }) {
  const h = useLoad(() => api<Health>(`${base}/control`), [base]);
  return (
    <details><summary>{t('Health, alerts and watering')}</summary>
      <State data={h.data} error={h.error}>{() => {
        const d = h.data!;
        return <>
          <p>{d.quiet ? t('Not reporting at the moment.') : t('Reporting.')} {d.readingsLastDay} {t('readings in the last day.')}</p>
          <ul className="list">{d.rules.map((r) => <li key={r.id}><small>{label(r.metric)} {label(r.comparison)} {r.threshold}: {r.message}</small>
            {owner && <button className="link" onClick={() => api(`${base}/rules/${r.id}`, 'DELETE').then(h.reload).catch(fail)}>{t('Remove')}</button>}</li>)}</ul>
          {owner && <>
            <Form submit={t('Add alert')} onSubmit={async (v) => { await api(`${base}/rules`, 'POST', { metric: v.metric, comparison: v.comparison, threshold: Number(v.threshold), message: v.message }); h.reload(); }}>
              <div className="grid2">
                <Field label={t('Reading')}><select name="metric"><Options values={['SOIL_MOISTURE', 'TEMPERATURE', 'LIGHT']} /></select></Field>
                <Field label={t('When it is')}><select name="comparison"><Options values={['BELOW', 'ABOVE']} /></select></Field>
                <Field label={t('Value')}><input name="threshold" type="number" step="any" required /></Field>
                <Field label={t('Tell me')}><input name="message" required maxLength={200} /></Field>
              </div>
            </Form>
            <Form submit={t('Save')} reset={false} onSubmit={async (v) => { await api(`${base}/control`, 'PUT', { acceptsCommands: v.accepts === 'on', quietAlertHours: num(v.quiet) }); h.reload(); }}>
              <Field label={t('Warn me when silent for (hours)')}><input name="quiet" type="number" min="1" max="168" defaultValue={d.quietAlertHours ?? ''} /></Field>
              <label className="check"><input type="checkbox" name="accepts" defaultChecked={d.acceptsCommands} /> {t('This device can water when asked')}</label>
            </Form>
            {d.acceptsCommands && <Form submit={t('Ask it to water')} onSubmit={async (v) => { if (confirm(t('Water now? Check nothing will flood.'))) await api(`${base}/commands`, 'POST', { seconds: Number(v.seconds) }); h.reload(); }}>
              <Field label={t('Seconds (at most 300)')}><input name="seconds" type="number" min="1" max="300" defaultValue={30} required /></Field>
            </Form>}
          </>}
          <ul className="list">{d.commands.map((c) => <li key={c.id}><small>{new Date(c.createdAt).toLocaleString()} · {c.seconds} s · {c.doneAt ? t('Device reported done') : c.deliveredAt ? t('Fetched by device') : t('Waiting (expires after 10 minutes)')}</small></li>)}</ul>
        </>;
      }}</State>
    </details>
  );
}
