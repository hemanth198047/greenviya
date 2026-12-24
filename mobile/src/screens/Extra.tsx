import { useState } from 'react';
import { Alert, Text } from 'react-native';
import { api } from '../api';
import { t } from '../i18n';
import { newRef, record, useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, nice, today, useAction, useTheme } from '../ui';

type Back = { back: () => void };
const day = (v: string | null) => (v ? v.slice(0, 10) : '');

export function Messages({ back }: Back) {
  const people = useCached<{ userId: string; displayName: string; expertField: string | null; unread: number }[]>('/messages');
  const [other, setOther] = useState<{ id: string; name: string }>();
  if (other) return <Thread id={other.id} name={other.name} back={() => { setOther(undefined); void people.reload(); }} />;
  return (
    <Screen title={t('Messages')} back={back} note={people.note} loading={people.loading} onRefresh={people.reload}>
      {people.data?.map((p) => <Card key={p.userId} title={p.displayName} lines={[p.expertField, p.unread > 0 && `${p.unread} ${t('unread')}`]}
        onPress={() => setOther({ id: p.userId, name: p.displayName })} />)}
      {people.data?.length === 0 && <Card title={t('Join a group to message its members.')} />}
    </Screen>
  );
}

function Thread({ id, name, back }: Back & { id: string; name: string }) {
  const list = useCached<{ id: string; mine: boolean; body: string; createdAt: string }[]>(`/messages/${id}`);
  const [body, setBody] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title={name} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((m) => <Card key={m.id} title={m.mine ? t('You') : name} lines={[m.body, day(m.createdAt)]}>
        {!m.mine && <Button quiet title={t('Report')} onPress={() => Alert.alert(t('Report'), m.body, [{ text: t('Cancel') },
          { text: t('Report'), onPress: () => { void run(async () => { await api(`/messages/report/${m.id}`, 'POST'); return t('Reported.'); }); } }])} />}
      </Card>)}
      <Input label={t('Message')} value={body} onChangeText={setBody} multiline maxLength={2000} />
      <Button title={t('Send')} disabled={busy || !body.trim()} onPress={() => run(async () => {
        await api(`/messages/${id}`, 'POST', { body: body.trim() });
        setBody('');
        await list.reload();
      })} />
    </Screen>
  );
}

interface Course { id: string; title: string; level: string; summary: string; lessons: number }
interface Detail { course: Course; lessons: { id: string; title: string; body: string; completed: boolean }[];
  quiz: { id: string; question: string; options: string[] }[]; certificate: { passedAt: string } | null }

export function Learn({ back }: Back) {
  const list = useCached<Course[]>('/academy/courses');
  const [open, setOpen] = useState<string>();
  if (open) return <CourseView id={open} back={() => setOpen(undefined)} />;
  return (
    <Screen title={t('Learn')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((c) => <Card key={c.id} title={c.title} lines={[nice(c.level), c.summary]} onPress={() => setOpen(c.id)} />)}
    </Screen>
  );
}

function CourseView({ id, back }: Back & { id: string }) {
  const c = useTheme();
  const detail = useCached<Detail>(`/academy/courses/${id}`);
  const [answers, setAnswers] = useState<number[]>([]);
  const { message, busy, run } = useAction();
  const d = detail.data;
  return (
    <Screen title={d?.course.title ?? t('Learn')} back={back} note={message || detail.note} loading={detail.loading} onRefresh={detail.reload}>
      {d?.lessons.map((l) => <Card key={l.id} title={l.title} lines={[l.body]}>
        <Button quiet title={l.completed ? t('Completed') : t('Mark as read')} disabled={busy || l.completed} onPress={() => run(async () => {
          const how = await record({ ref: newRef(), path: `/academy/lessons/${l.id}/complete`, method: 'PUT', body: {}, label: l.title });
          if (how === 'queued') return t('Saved on this phone; it will be sent later.');
          await detail.reload();
        })} />
      </Card>)}
      {d?.quiz.map((q, i) => <Card key={q.id} title={q.question}>
        {q.options.map((o, n) => <Button key={o} quiet={answers[i] !== n} title={o} onPress={() => { const next = [...answers]; next[i] = n; setAnswers(next); }} />)}
      </Card>)}
      {!!d?.quiz.length && <Button title={t('Check my answers')} disabled={busy || answers.filter((a) => a !== undefined).length !== d.quiz.length} onPress={() => run(async () => {
        const r = await api<{ score: number; total: number; passed: boolean }>(`/academy/courses/${id}/quiz`, 'POST', { answers });
        await detail.reload();
        return `${r.score}/${r.total} ${r.passed ? t('Passed') : t('Try again')}`;
      })} />}
      {d?.certificate && <Text style={{ color: c.ink }}>{t('Certificate earned')} {day(d.certificate.passedAt)}</Text>}
    </Screen>
  );
}

export function Volunteering({ back }: Back) {
  const list = useCached<{ activityId: string; project: string; activity: string; startsAt: string; name: string; hours: number }[]>('/volunteering');
  return (
    <Screen title={t('My volunteering')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((p) => <Card key={p.activityId} title={p.activity} lines={[p.project, day(p.startsAt), `${p.hours} ${t('hours')}`]} />)}
      {list.data?.length === 0 && <Card title={t('Nothing yet. Join an activity from a project on the website.')} />}
    </Screen>
  );
}

/** Goals and sensors belong to a garden, so both start by choosing one. */
function PickGarden({ title, back, children }: Back & { title: string; children: (id: string) => React.ReactNode }) {
  const list = useCached<{ id: string; name: string }[]>('/gardens');
  const [garden, setGarden] = useState<{ id: string; name: string }>();
  if (garden) return <Screen title={garden.name} back={() => setGarden(undefined)}>{children(garden.id)}</Screen>;
  return (
    <Screen title={title} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((g) => <Card key={g.id} title={g.name} onPress={() => setGarden(g)} />)}
    </Screen>
  );
}

function GoalList({ gardenId }: { gardenId: string }) {
  const list = useCached<{ id: string; title: string; target: number; progress: number; dueOn: string | null }[]>(`/gardens/${gardenId}/goals`);
  const [title, setTitle] = useState('');
  const [target, setTarget] = useState('1');
  const { message, busy, run } = useAction();
  return <>
    {!!(message || list.note) && <Card title={message || list.note} />}
    {list.data?.map((g) => <Card key={g.id} title={g.title} lines={[`${g.progress}/${g.target}`, day(g.dueOn)]}>
      <Button quiet title="+1" disabled={busy || g.progress >= g.target} onPress={() => run(async () => {
        const how = await record({ ref: newRef(), path: `/gardens/${gardenId}/goals/${g.id}/progress`, method: 'PUT', body: { value: g.progress + 1 }, label: g.title });
        if (how === 'queued') return t('Saved on this phone; it will be sent later.');
        await list.reload();
      })} />
    </Card>)}
    <Input label={t('New goal')} value={title} onChangeText={setTitle} maxLength={150} />
    <Input label={t('Target number')} value={target} onChangeText={setTarget} keyboardType="number-pad" />
    <Button title={t('Add')} disabled={busy || !title.trim() || !(Number(target) >= 1)} onPress={() => run(async () => {
      await api(`/gardens/${gardenId}/goals`, 'POST', { title: title.trim(), target: Math.round(Number(target)) });
      setTitle('');
      await list.reload();
    })} />
  </>;
}

function SensorList({ gardenId }: { gardenId: string }) {
  const list = useCached<{ id: string; name: string; lastSeenAt: string | null; soilMoisture: number | null; temperature: number | null; light: number | null; simulated: boolean }[]>(`/gardens/${gardenId}/devices`);
  return <>
    {!!list.note && <Card title={list.note} />}
    <Button quiet title={t('Refresh')} onPress={() => { void list.reload(); }} />
    {list.data?.map((d) => <Card key={d.id} title={d.name} lines={[d.simulated && t('Simulated device'),
      d.soilMoisture !== null && `${t('Soil moisture')}: ${d.soilMoisture}%`, d.temperature !== null && `${t('Temperature')}: ${d.temperature} °C`,
      d.light !== null && `${t('Light')}: ${d.light}`, d.lastSeenAt ? `${t('Last heard')}: ${day(d.lastSeenAt)}` : t('No readings yet')]} />)}
    {list.data?.length === 0 && <Card title={t('No sensors. Add one on the website.')} />}
  </>;
}

export const Goals = ({ back }: Back) => <PickGarden title={t('Garden goals')} back={back}>{(id) => <GoalList gardenId={id} />}</PickGarden>;
export const Sensors = ({ back }: Back) => <PickGarden title={t('Sensors')} back={back}>{(id) => <SensorList gardenId={id} />}</PickGarden>;

interface Advice { summary: string; points: string[]; cautions: string[]; proposedTasks: { title: string; dueOn: string }[] }

export function Assistants({ back }: Back) {
  const list = useCached<{ key: string; name: string; job: string }[]>('/specialists');
  const [key, setKey] = useState('care');
  const [question, setQuestion] = useState('');
  const [advice, setAdvice] = useState<Advice>();
  const [added, setAdded] = useState<string[]>([]);
  const { message, busy, run } = useAction();
  return (
    <Screen title={t('Specialist assistants')} back={back} note={message || list.note}>
      <Chips values={list.data?.map((s) => s.key) ?? []} value={key} onChange={(v) => { setKey(v); setAdvice(undefined); }} />
      <Card title={list.data?.find((s) => s.key === key)?.job ?? ''} />
      <Input label={t('Your question')} value={question} onChangeText={setQuestion} multiline maxLength={1000} />
      <Button title={t('Ask')} disabled={busy || !question.trim()} onPress={() => run(async () => {
        setAdded([]);
        setAdvice(await api<Advice>(`/specialists/${key}`, 'POST', { question: question.trim() }));
      })} />
      {advice && <>
        <Card title={advice.summary} lines={[...advice.points, ...advice.cautions, t('AI advice; check important points.')]} />
        {advice.proposedTasks.map((x) => <Card key={x.title} title={x.title} lines={[day(x.dueOn) || today()]}>
          <Button quiet title={added.includes(x.title) ? t('Added') : t('Add to tasks')} disabled={busy || added.includes(x.title)}
            onPress={() => run(async () => { await api('/tasks', 'POST', x); setAdded([...added, x.title]); })} />
        </Card>)}
      </>}
    </Screen>
  );
}

export function Security({ back }: Back) {
  const c = useTheme();
  const status = useCached<{ enabled: boolean }>('/account/mfa');
  const [secret, setSecret] = useState('');
  const [code, setCode] = useState('');
  const [recovery, setRecovery] = useState<string[]>();
  const { message, busy, run } = useAction();
  const on = status.data?.enabled;
  return (
    <Screen title={t('Two-step sign-in')} back={back} note={message || status.note}>
      {on && <Card title={t('On. Signing in needs your password and a code.')} />}
      {!on && !secret && <Button title={t('Set up')} disabled={busy} onPress={() => run(async () => { setSecret((await api<{ secret: string }>('/account/mfa/setup', 'POST')).secret); })} />}
      {!on && !!secret && <Card title={t('Type this key into your authenticator app')}><Text selectable style={{ color: c.ink }}>{secret}</Text></Card>}
      {(on || !!secret) && <>
        <Input label={t('Code')} value={code} onChangeText={setCode} autoCapitalize="characters" maxLength={20} />
        <Button title={on ? t('Turn off') : t('Turn on')} disabled={busy || !code.trim()} onPress={() => run(async () => {
          if (on) await api('/account/mfa/disable', 'POST', { code: code.trim() });
          else setRecovery((await api<{ recoveryCodes: string[] }>('/account/mfa/confirm', 'POST', { code: code.trim() })).recoveryCodes);
          setCode('');
          setSecret('');
          await status.reload();
        })} />
      </>}
      {recovery && <Card title={t('Save these recovery codes now. Each works once and they are not shown again.')}><Text selectable style={{ color: c.ink }}>{recovery.join('\n')}</Text></Card>}
    </Screen>
  );
}

export function Suggestions({ back }: Back) {
  const list = useCached<{ species: { id: string; commonName: string }; reasons: string[]; cautions: string[] }[]>('/recommendations');
  return (
    <Screen title={t('Plants suggested for you')} back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((r) => <Card key={r.species.id} title={r.species.commonName} lines={[...r.reasons, ...r.cautions]} />)}
    </Screen>
  );
}

export function Around({ back }: Back) {
  type Item = { id: string; title: string; detail: string };
  const feed = useCached<{ community: Item[]; projects: Item[]; learning: Item[] }>('/home/feed');
  const plan = useCached<{ plan: string; aiRequestsPerDay: number }>('/me/plan');
  const part = (name: string, items?: Item[]) => items?.length ? <>
    <Card title={name} />
    {items.map((i) => <Card key={name + i.id} title={i.title} lines={[i.detail]} />)}
  </> : null;
  return (
    <Screen title={t('Around you')} back={back} note={feed.note} loading={feed.loading} onRefresh={feed.reload}>
      {plan.data && <Card title={`${t('Your plan')}: ${nice(plan.data.plan)}`} lines={[`${plan.data.aiRequestsPerDay} ${t('AI requests a day')}`]} />}
      {part(t('Community'), feed.data?.community)}
      {part(t('Projects'), feed.data?.projects)}
      {part(t('Learning'), feed.data?.learning)}
    </Screen>
  );
}
