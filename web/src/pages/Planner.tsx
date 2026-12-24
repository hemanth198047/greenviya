import { useState } from 'react';
import { api } from '../api';
import { Field, Form, date } from '../ui';
import { t } from '../i18n';

interface Step { title: string; dueOn: string; why: string }

export function PlannerSection() {
  const [plan, setPlan] = useState<{ summary: string; steps: Step[] }>();
  return (
    <section>
      <h2>{t('Plan it for me')}</h2>
      <p className="muted">{t('Describe a goal. The plan is a suggestion; nothing is added until you choose it.')}</p>
      <Form submit="Make a plan" reset={false} onSubmit={async (v) => setPlan(await api('/agent/plan', 'POST', { goal: v.goal }))}>
        <Field label={t('Goal')}><input name="goal" required maxLength={500} placeholder={t('Grow herbs for the kitchen by March')} /></Field>
      </Form>
      {plan && <>
        <p>{plan.summary}</p>
        <ul className="list">{plan.steps.map((s, i) => (
          <li key={i}><div><strong>{s.title}</strong><small>{date(s.dueOn)} · {s.why}</small></div>
            <button onClick={async () => { await api('/tasks', 'POST', { title: s.title, dueOn: s.dueOn }); setPlan({ ...plan, steps: plan.steps.filter((x) => x !== s) }); }}>{t('Add task')}</button></li>
        ))}</ul>
      </>}
    </section>
  );
}
