import { t } from '../i18n';
import { useState } from 'react';

// Original story written for this app. Each choice leads to another page; there is no losing.
const PAGES: Record<string, { text: string; choices: [string, string][] }> = {
  start: { text: 'Mira finds a small brown seed in her pocket. Where should it sleep?', choices: [['In soft, damp soil', 'soil'], ['On a dry shelf', 'shelf']] },
  shelf: { text: 'The seed waits and waits. Nothing happens. A seed needs water to wake up.', choices: [['Give it soil and water', 'soil']] },
  soil: { text: 'After a few days a tiny white root pushes down. What will come next?', choices: [['A shoot reaching up', 'shoot']] },
  shoot: { text: 'Two green leaves open. A caterpillar is looking at them. What should Mira do?', choices: [['Watch it and share a leaf', 'share'], ['Move it gently to a wild plant', 'move']] },
  share: { text: 'The caterpillar eats a little and later flies past as a butterfly. The plant grows new leaves.', choices: [['Read on', 'flower']] },
  move: { text: 'The caterpillar finds plenty to eat by the fence. Mira’s plant stands tall.', choices: [['Read on', 'flower']] },
  flower: { text: 'A yellow flower opens and a bee visits. Soon there are new seeds, ready for someone’s pocket. The end.', choices: [['Start again', 'start']] },
};

export function Story() {
  const [at, setAt] = useState('start');
  return (
    <section><h2>{t('Story: the pocket seed')}</h2>
      <p aria-live="polite">{PAGES[at].text}</p>
      <div className="actions">{PAGES[at].choices.map(([name, to]) => <button key={name} className="ghost" onClick={() => setAt(to)}>{name}</button>)}</div>
    </section>
  );
}
