import { useEffect, useState } from 'react';
import { Alert } from 'react-native';
import { discard, pending, sync, useCached, type Pending } from '../offline';
import { enablePush } from '../push';
import { Button, Card, Input, Screen, nice, useAction } from '../ui';
import { Inspections, Journal, Observe } from './Field';

interface Species { id: string; commonName: string; scientificName: string; regionalNames: string; description: string; sunlight: string; toxicityNote: string | null }

function Plants({ back }: { back: () => void }) {
  const list = useCached<Species[]>('/species');
  const [q, setQ] = useState('');
  const word = q.trim().toLowerCase();
  return (
    <Screen title="Plants" back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      <Input label="Search" value={q} onChangeText={setQ} />
      {list.data?.filter((s) => `${s.commonName} ${s.scientificName} ${s.regionalNames}`.toLowerCase().includes(word)).map((s) => (
        <Card key={s.id} title={s.commonName} lines={[s.scientificName, s.description, `${nice(s.sunlight)} sun`, s.toxicityNote && `Safety: ${s.toxicityNote}`]} />
      ))}
    </Screen>
  );
}

function Alerts({ back }: { back: () => void }) {
  const list = useCached<{ id: string; title: string; body: string }[]>('/notifications');
  return (
    <Screen title="Alerts" back={back} note={list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((n) => <Card key={n.id} title={n.title} lines={[n.body]} />)}
    </Screen>
  );
}

function Waiting({ back }: { back: () => void }) {
  const [items, setItems] = useState<Pending[]>([]);
  const { message, busy, run } = useAction();
  const load = () => { void pending().then(setItems); };
  useEffect(load, []);
  return (
    <Screen title="Waiting to send" back={back} note={message || (items.length ? '' : 'Everything has been sent.')}>
      <Button title="Send now" disabled={busy || !items.length} onPress={() => run(async () => {
        const left = await sync();
        load();
        return left ? `${left} still waiting.` : 'All sent.';
      })} />
      {items.map((i) => (
        <Card key={i.ref} title={i.label} lines={[i.problem ? `Refused: ${i.problem}` : 'Not sent yet']}>
          <Button quiet title="Discard" onPress={() => Alert.alert('Discard this record?', i.label, [{ text: 'Keep' }, { text: 'Discard', style: 'destructive', onPress: () => { void discard(i.ref).then(load); } }])} />
        </Card>
      ))}
    </Screen>
  );
}

const PAGES = { journal: ['Journal', Journal], observe: ['Observe nature', Observe], plants: ['Plant encyclopedia', Plants], trees: ['Tree inspections', Inspections], alerts: ['Alerts', Alerts], waiting: ['Waiting to send', Waiting] } as const;

export function More({ onSignOut }: { onSignOut: () => void }) {
  const [page, setPage] = useState<keyof typeof PAGES>();
  const { message, run } = useAction();
  if (page) {
    const Page = PAGES[page][1];
    return <Page back={() => setPage(undefined)} />;
  }
  return (
    <Screen title="More" note={message}>
      {Object.entries(PAGES).map(([key, [title]]) => <Card key={key} title={title} onPress={() => setPage(key as keyof typeof PAGES)} />)}
      <Button quiet title="Turn on reminders" onPress={() => run(enablePush)} />
      <Button quiet title="Sign out" onPress={() => {
        void pending().then((q) => {
          if (!q.length) return onSignOut();
          Alert.alert('Sign out?', `${q.length} unsent record(s) will be deleted.`, [{ text: 'Stay' }, { text: 'Sign out', style: 'destructive', onPress: onSignOut }]);
        });
      }} />
    </Screen>
  );
}
