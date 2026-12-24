import { useState } from 'react';
import { api } from '../api';
import { Story } from './Story';
import { Field, Form, Options, State, useLoad } from '../ui';

interface Kid { id: string; nickname: string; ageBand: string; activities: number; days: number }

// The games run on the device with no child accounts, social features, timers or streaks. A grown-up may
// create nickname-only profiles, and then finished activities are saved to the grown-up's account.
const PAIRS = ['🌻', '🐝', '🦋', '🐸', '🌳', '🐞'];
const shuffled = () => [...PAIRS, ...PAIRS].map((v) => ({ v, k: Math.random() })).sort((a, b) => a.k - b.k).map((c) => c.v);

const QUIZ = [
  { q: 'Which part of a plant drinks water from the soil?', options: ['Flower', 'Root', 'Fruit'], answer: 1 },
  { q: 'What do plants use to make their food?', options: ['Sunlight', 'Moonlight', 'Sand'], answer: 0 },
  { q: 'Who helps flowers make seeds?', options: ['Bees', 'Cars', 'Stones'], answer: 0 },
  { q: 'What does a caterpillar become?', options: ['A bird', 'A butterfly', 'A frog'], answer: 1 },
];

const HUNT = ['A leaf bigger than your hand', 'Something a bird might eat', 'Two different kinds of bark', 'A flower that has a smell', 'An insect (look, do not touch)', 'A seed'];

function Memory({ onDone }: { onDone: () => void }) {
  const [cards, setCards] = useState(shuffled);
  const [open, setOpen] = useState<number[]>([]);
  const [found, setFound] = useState<string[]>([]);
  function flip(i: number) {
    if (open.includes(i) || found.includes(cards[i])) return;
    const next = open.length === 2 ? [i] : [...open, i];
    setOpen(next);
    if (next.length === 2 && cards[next[0]] === cards[next[1]]) {
      setFound([...found, cards[i]]);
      if (found.length + 1 === PAIRS.length) onDone();
    }
  }
  return (
    <section><h2>Find the pairs</h2>
      <div className="memory">{cards.map((c, i) => {
        const shown = open.includes(i) || found.includes(c);
        return <button key={i} className="ghost" aria-label={shown ? c : `Hidden card ${i + 1}`} onClick={() => flip(i)}>{shown ? c : '🍃'}</button>;
      })}</div>
      {found.length === PAIRS.length && <p role="status">You found them all!</p>}
      <button onClick={() => { setCards(shuffled()); setOpen([]); setFound([]); }}>New game</button>
    </section>
  );
}

function Profiles({ kids, reload, onStartKidsMode }: { kids: Kid[]; reload: () => void; onStartKidsMode: () => void }) {
  return (
    <section><h2>For grown-ups</h2>
      <p className="muted">Optional profiles hold only a nickname, an age band and which activities were finished.</p>
      <ul className="list">{kids.map((k) => (
        <li key={k.id}><div><strong>{k.nickname}</strong><small>{k.activities} activities on {k.days} day(s)</small></div>
          <button className="ghost" onClick={async () => { if (confirm(`Delete ${k.nickname}'s profile and record?`)) { await api(`/kids/${k.id}`, 'DELETE'); reload(); } }}>Delete</button></li>
      ))}</ul>
      <Form submit="Add profile" onSubmit={async (v) => { await api('/kids', 'POST', v); reload(); }}>
        <div className="grid2"><Field label="Nickname"><input name="nickname" required maxLength={30} /></Field>
          <Field label="Age"><select name="ageBand"><Options values={['UNDER_6', '6_TO_9', '10_TO_12']} /></select></Field></div>
      </Form>
      <button onClick={onStartKidsMode}>Start children's mode</button>
      <p className="muted">Shows only this page until your password is entered. It is a convenience, not a parental control: use your device's controls too.</p>
    </section>
  );
}

export function ExitKids({ onExit }: { onExit: () => void }) {
  return (
    <details><summary>Grown-ups: leave children's mode</summary>
      <Form submit="Leave" onSubmit={async (v) => { await api('/account/verify-password', 'POST', { password: v.password }); onExit(); }}>
        <Field label="Your password"><input name="password" type="password" required autoComplete="current-password" /></Field>
      </Form>
    </details>
  );
}

export function KidsPage({ onStartKidsMode }: { onStartKidsMode?: () => void }) {
  const [answers, setAnswers] = useState<Record<number, number>>({});
  const [hunted, setHunted] = useState<string[]>([]);
  const [who, setWho] = useState('');
  const [note, setNote] = useState('');
  const kids = useLoad(() => api<Kid[]>('/kids'));
  async function record(activity: string) {
    if (!who) return;
    try {
      await api(`/kids/${who}/activities`, 'POST', { activity });
      setNote('Saved. Well done!');
      kids.reload();
    } catch (e) {
      setNote((e as Error).message);
    }
  }
  return (
    <>
      <h1>Green Kids</h1>
      <p className="muted">For grown-ups: stay with young children outdoors, and remind them not to taste any plant.</p>
      {!!kids.data?.length && <Field label="Who is playing?"><select value={who} onChange={(e) => setWho(e.target.value)}><option value="">Just playing</option>
        {kids.data.map((k) => <option key={k.id} value={k.id}>{k.nickname}</option>)}</select></Field>}
      {note && <p role="status">{note}</p>}
      <Memory onDone={() => record('MEMORY')} />
      <section><h2>Nature quiz</h2>{QUIZ.map((q, i) => (
        <fieldset key={q.q}><legend>{q.q}</legend>
          {q.options.map((o, j) => <label key={o} className="check"><input type="radio" name={`k${i}`} onChange={() => {
            const next = { ...answers, [i]: j };
            setAnswers(next);
            if (QUIZ.every((x, n) => next[n] === x.answer)) record('QUIZ');
          }} /> {o}</label>)}
          {answers[i] !== undefined && <p role="status">{answers[i] === q.answer ? 'Yes, well done!' : 'Good try. Pick again.'}</p>}
        </fieldset>
      ))}</section>
      <section><h2>Scavenger hunt</h2>{HUNT.map((h) => <label key={h} className="check"><input type="checkbox" onChange={(e) => {
        const next = e.target.checked ? [...hunted, h] : hunted.filter((x) => x !== h);
        setHunted(next);
        if (next.length === HUNT.length) record('HUNT');
      }} /> {h}</label>)}</section>
      <Story />
      <section><h2>Grow a seed</h2>
        <ol><li>Put damp cotton in a clear jar.</li><li>Press a green gram seed against the glass.</li><li>Keep it near a window and keep the cotton damp.</li><li>Draw what you see each day. Which comes first, the root or the shoot?</li></ol>
        {who && <button className="ghost" onClick={() => record('SEED')}>I planted my seed</button>}
      </section>
      {onStartKidsMode && <State data={kids.data} error={kids.error}>{() => <Profiles kids={kids.data!} reload={kids.reload} onStartKidsMode={onStartKidsMode} />}</State>}
    </>
  );
}
