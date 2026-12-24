import { useState } from 'react';

// Runs entirely on the device: no accounts, social features, tracking, scores saved, timers or streaks.
const PAIRS = ['🌻', '🐝', '🦋', '🐸', '🌳', '🐞'];
const shuffled = () => [...PAIRS, ...PAIRS].map((v) => ({ v, k: Math.random() })).sort((a, b) => a.k - b.k).map((c) => c.v);

const QUIZ = [
  { q: 'Which part of a plant drinks water from the soil?', options: ['Flower', 'Root', 'Fruit'], answer: 1 },
  { q: 'What do plants use to make their food?', options: ['Sunlight', 'Moonlight', 'Sand'], answer: 0 },
  { q: 'Who helps flowers make seeds?', options: ['Bees', 'Cars', 'Stones'], answer: 0 },
  { q: 'What does a caterpillar become?', options: ['A bird', 'A butterfly', 'A frog'], answer: 1 },
];

const HUNT = ['A leaf bigger than your hand', 'Something a bird might eat', 'Two different kinds of bark', 'A flower that has a smell', 'An insect (look, do not touch)', 'A seed'];

function Memory() {
  const [cards, setCards] = useState(shuffled);
  const [open, setOpen] = useState<number[]>([]);
  const [found, setFound] = useState<string[]>([]);
  function flip(i: number) {
    if (open.includes(i) || found.includes(cards[i])) return;
    const next = open.length === 2 ? [i] : [...open, i];
    setOpen(next);
    if (next.length === 2 && cards[next[0]] === cards[next[1]]) setFound([...found, cards[i]]);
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

export function KidsPage() {
  const [answers, setAnswers] = useState<Record<number, number>>({});
  return (
    <>
      <h1>Green Kids</h1>
      <p className="muted">For grown-ups: stay with young children outdoors, and remind them not to taste any plant.</p>
      <Memory />
      <section><h2>Nature quiz</h2>{QUIZ.map((q, i) => (
        <fieldset key={q.q}><legend>{q.q}</legend>
          {q.options.map((o, j) => <label key={o} className="check"><input type="radio" name={`k${i}`} onChange={() => setAnswers({ ...answers, [i]: j })} /> {o}</label>)}
          {answers[i] !== undefined && <p role="status">{answers[i] === q.answer ? 'Yes, well done!' : 'Good try. Pick again.'}</p>}
        </fieldset>
      ))}</section>
      <section><h2>Scavenger hunt</h2>{HUNT.map((h) => <label key={h} className="check"><input type="checkbox" /> {h}</label>)}</section>
      <section><h2>Grow a seed</h2>
        <ol><li>Put damp cotton in a clear jar.</li><li>Press a green gram seed against the glass.</li><li>Keep it near a window and keep the cotton damp.</li><li>Draw what you see each day. Which comes first, the root or the shoot?</li></ol>
      </section>
    </>
  );
}
