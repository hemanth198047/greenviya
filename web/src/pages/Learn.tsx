import { CourseEditor } from './Shared';
import { CourseWork, PathList, Teaching } from './Extras';
import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api';
import { Form, State, date, label, useLoad } from '../ui';
import { t } from '../i18n';

interface Course { id: string; title: string; level: string; summary: string; reviewStatus: string; lessons: number; completed: number; bestScore: number | null; questions: number }
interface Detail {
  course: Course;
  lessons: { id: string; title: string; body: string; videoUrl: string | null; completed: boolean }[];
  quiz: { id: string; question: string; options: string[] }[];
  certificate: { learner: string; course: string; passedAt: string } | null;
}

export function AcademyPage() {
  const { data, error, reload } = useLoad(() => api<Course[]>('/academy/courses'));
  return (
    <>
      <h1>{t('Nature Academy')}</h1>
      <p className="muted">{t('Starter courses, not yet expert reviewed.')}</p>
      <Link className="button" to="/kids">{t('Green Kids')}</Link>
      <PathList />
      <Teaching courses={data ?? []} onChange={reload} />
      <State data={data} error={error}>{() => <div className="cards">{data!.map((c) => (
        <Link key={c.id} to={`/learn/${c.id}`} className="card"><h3>{c.title}</h3><p>{c.summary}</p>
          <small>{label(c.level)} · {c.completed}{' '}{t('of')}{' '}{c.lessons}{' '}{t('lessons')}{c.bestScore != null && ` · best quiz ${c.bestScore}/${c.questions}`}</small></Link>
      ))}</div>}</State>
    </>
  );
}

export function CoursePage() {
  const { id } = useParams();
  const { data, error, reload } = useLoad(() => api<Detail>(`/academy/courses/${id}`), [id]);
  const [result, setResult] = useState('');
  return (
    <State data={data} error={error}>{() => {
      const d = data!;
      return (
        <>
          <h1>{d.course.title}</h1>
          <p className="muted">{d.course.summary}</p>
          {d.lessons.map((l, i) => (
            <details key={l.id}><summary>{l.completed ? '✓ ' : ''}{i + 1}. {l.title}</summary>
              <p className="pre">{l.body}</p>
              {l.videoUrl && <p><a href={l.videoUrl} target="_blank" rel="noreferrer noopener">{t('Watch the video (opens another site)')}</a></p>}
              {!l.completed && <button onClick={async () => { await api(`/academy/lessons/${l.id}/complete`, 'PUT'); reload(); }}>{t('Mark as read')}</button>}
            </details>
          ))}
          <section><h2>{t('Quiz')}</h2>
            <p className="muted">{t('70% or more passes.')}</p>
            <Form submit="Check answers" reset={false} onSubmit={async (v) => {
              const r = await api<{ score: number; total: number; passed: boolean }>(`/academy/courses/${id}/quiz`, 'POST', { answers: d.quiz.map((q) => Number(v[q.id])) });
              setResult(`${r.score} of ${r.total}. ${r.passed ? 'Passed.' : 'Read the lessons again and retry.'}`);
              reload();
            }}>
              {d.quiz.map((q) => <fieldset key={q.id}><legend>{q.question}</legend>{q.options.map((o, i) => <label key={o} className="check"><input type="radio" name={q.id} value={i} required /> {o}</label>)}</fieldset>)}
            </Form>
            {result && <p className="banner" role="status">{result}</p>}
          </section>
          <CourseWork courseId={d.course.id} onChange={reload} />
          <Teacher course={d.course} lessons={d.lessons} done={reload} />
          {d.certificate && <section className="certificate">
            <h2>{t('Certificate of completion')}</h2>
            <p><b>{d.certificate.learner}</b>{' '}{t('completed')}{' '}<b>{d.certificate.course}</b>{' '}{t('on')}{' '}{date(d.certificate.passedAt)}.</p>
            <small>{t('A Greenviya learning record, not an accredited qualification.')}</small>
            <button className="ghost" onClick={() => window.print()}>{t('Print')}</button>
          </section>}
        </>
      );
    }}</State>
  );
}

function Teacher(props: Parameters<typeof CourseEditor>[0]) {
  const mine = useLoad(() => api<{ id: string }[]>('/academy/teaching'), [props.course.id]);
  return mine.data?.some((c) => c.id === props.course.id) ? <CourseEditor {...props} /> : null;
}
