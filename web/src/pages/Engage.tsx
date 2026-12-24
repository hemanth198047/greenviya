import { useState } from 'react';
import { api } from '../api';
import type { Species } from '../types';
import { Empty, State, date, useLoad } from '../ui';
import { t } from '../i18n';

interface Badge { title: string; description: string; progress: number; target: number }
interface Challenge { id: string; title: string; description: string; target: number; startsOn: string; endsOn: string; joined: boolean; progress: number }

function Flashcards() {
  const species = useLoad(() => api<Species[]>('/species'));
  const [n, setN] = useState(0);
  const [shown, setShown] = useState(false);
  return (
    <section>
      <h2>{t('Plant flashcards')}</h2>
      <State data={species.data} error={species.error}>{() => {
        const s = species.data![n % species.data!.length];
        if (!s) return <Empty title={t('No plants yet')} />;
        return (
          <div className="card center">
            <h3>{s.commonName}</h3>
            {shown ? <p><i>{s.scientificName}</i><br />{s.family}<br />{s.description}</p> : <p className="muted">{t('What is its scientific name and family?')}</p>}
            <div className="actions">
              <button onClick={() => setShown(!shown)}>{shown ? 'Hide' : 'Show answer'}</button>
              <button className="ghost" onClick={() => { setN(n + 1 + Math.floor(Math.random() * 5)); setShown(false); }}>{t('Next card')}</button>
            </div>
          </div>
        );
      }}</State>
    </section>
  );
}

export function GoalsPage() {
  const badges = useLoad(() => api<Badge[]>('/badges'));
  const challenges = useLoad(() => api<Challenge[]>('/challenges'));
  return (
    <>
      <h1>{t('Badges and challenges')}</h1>
      <p className="muted">{t('Join what you like. There are no streaks, rankings or penalties.')}</p>
      <section><h2>{t('Challenges')}</h2>
        <State data={challenges.data} error={challenges.error}>{() => challenges.data!.length ? <ul className="list">{challenges.data!.map((c) => (
          <li key={c.id}><div><strong>{c.title}</strong><small>{c.description} · {date(c.startsOn)}{' '}{t('to')}{' '}{date(c.endsOn)}{c.joined && ` · ${c.progress} of ${c.target}`}</small></div>
            <button className={c.joined ? 'ghost' : ''} onClick={async () => { await api(`/challenges/${c.id}/membership`, c.joined ? 'DELETE' : 'PUT'); challenges.reload(); }}>{c.joined ? 'Leave' : 'Join'}</button></li>
        ))}</ul> : <Empty title={t('No challenges running')} />}</State>
      </section>
      <section><h2>{t('Badges')}</h2>
        <State data={badges.data} error={badges.error}>{() => <div className="cards">{badges.data!.map((b) => (
          <article key={b.title} className="card"><h3>{b.progress >= b.target ? '🏅 ' : ''}{b.title}</h3><p>{b.description}</p><small>{b.progress}{' '}{t('of')}{' '}{b.target}</small></article>
        ))}</div>}</State>
      </section>
      <Flashcards />
    </>
  );
}
