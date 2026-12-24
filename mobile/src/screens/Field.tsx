import { useState } from 'react';
import { Image, Switch, Text, View } from 'react-native';
import { newRef, record, useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, nice, takePhoto, today, useAction, useTheme } from '../ui';
import { t as tr } from '../i18n';

const QUEUED = 'Saved on this phone; it will be sent later.';

export function Journal({ back }: { back: () => void }) {
  const list = useCached<{ id: string; entryDate: string; title: string; body: string }[]>('/journal');
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const { message, busy, run } = useAction();
  return (
    <Screen title={tr('Journal')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      <Input label={tr('Title')} value={title} onChangeText={setTitle} maxLength={150} />
      <Input label={tr('What did you notice?')} value={body} onChangeText={setBody} multiline maxLength={10000} />
      <Button title={tr('Save entry')} disabled={busy || !title.trim() || !body.trim()} onPress={() => run(async () => {
        const ref = newRef();
        const how = await record({ ref, path: '/journal', label: title, body: { entryDate: today(), title: title.trim(), body, clientRef: ref } });
        setTitle('');
        setBody('');
        if (how === 'queued') return tr(QUEUED);
        await list.reload();
      })} />
      {list.data?.map((e) => <Card key={e.id} title={e.title} lines={[e.entryDate, e.body]} />)}
    </Screen>
  );
}

const GROUPS = ['BIRD', 'BUTTERFLY', 'INSECT', 'TREE', 'WILDFLOWER', 'FUNGUS', 'MAMMAL', 'REPTILE', 'AMPHIBIAN', 'OTHER'];

/** Private unless shared. Location is not collected on the phone. */
export function Observe({ back }: { back: () => void }) {
  const c = useTheme();
  const list = useCached<{ id: string; taxonGroup: string; name: string | null; observedAt: string; notes: string | null }[]>('/observations?mine=true');
  const [group, setGroup] = useState('BIRD');
  const [name, setName] = useState('');
  const [notes, setNotes] = useState('');
  const [photo, setPhoto] = useState('');
  const [shared, setShared] = useState(false);
  const { message, busy, run } = useAction();
  return (
    <Screen title={tr('Observe nature')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      <Chips values={GROUPS} value={group} onChange={setGroup} />
      <Input label={tr('Name, if you know it')} value={name} onChangeText={setName} maxLength={120} />
      <Input label={tr('Notes')} value={notes} onChangeText={setNotes} multiline maxLength={2000} />
      <Button quiet title={photo ? tr('Retake photo') : tr('Take a photo')} onPress={() => run(async () => { setPhoto((await takePhoto()) ?? photo); })} />
      {!!photo && <Image source={{ uri: photo }} accessibilityLabel={tr('Photo to attach')} style={{ width: '100%', height: 200, borderRadius: 16 }} />}
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 10 }}>
        <Switch accessibilityLabel={tr('Share with the community')} value={shared} onValueChange={setShared} /><Text style={{ color: c.ink }}>{tr('Share with the community')}</Text>
      </View>
      <Button title={tr('Save observation')} disabled={busy} onPress={() => run(async () => {
        const ref = newRef();
        const how = await record({ ref, path: '/observations', label: `${nice(group)} ${name}`, photo: photo || undefined, photoPath: '/observations/{id}/photo',
          body: { taxonGroup: group, name: name.trim() || null, notes: notes.trim() || null, observedAt: new Date().toISOString(), shared, sensitive: false, clientRef: ref } });
        setName('');
        setNotes('');
        setPhoto('');
        if (how === 'queued') return tr(QUEUED);
        await list.reload();
        return 'Saved.';
      })} />
      {list.data?.map((o) => <Card key={o.id} title={o.name ?? nice(o.taxonGroup)} lines={[o.observedAt.slice(0, 10), o.notes]} />)}
    </Screen>
  );
}

interface Tree { id: string; tag: string; speciesName: string; lastChecked: string | null; alive: boolean | null }

function Trees({ projectId, back }: { projectId: string; back: () => void }) {
  const list = useCached<Tree[]>(`/projects/${projectId}/trees`);
  const [open, setOpen] = useState('');
  const [health, setHealth] = useState('GOOD');
  const [height, setHeight] = useState('');
  const { message, busy, run } = useAction();
  const check = (t: Tree, alive: boolean) => run(async () => {
    const ref = newRef();
    const how = await record({ ref, path: `/projects/${projectId}/trees/${t.id}/checks`, label: `Tree ${t.tag}`,
      body: { checkedOn: today(), alive, health: alive ? health : null, heightCm: Number(height) > 0 ? Number(height) : null, clientRef: ref } });
    setOpen('');
    setHeight('');
    if (how === 'queued') return tr(QUEUED);
    await list.reload();
    return 'Inspection recorded.';
  });
  return (
    <Screen title={tr('Tree inspections')} back={back} note={message || list.note} loading={list.loading} onRefresh={list.reload}>
      {list.data?.map((t) => (
        <Card key={t.id} title={`${t.tag} · ${t.speciesName}`} onPress={() => setOpen(open === t.id ? '' : t.id)}
          lines={[t.lastChecked ? `${t.alive ? 'Alive' : 'Lost'} on ${t.lastChecked}` : 'Never checked']}>
          {open === t.id && <>
            <Chips values={['GOOD', 'FAIR', 'POOR']} value={health} onChange={setHealth} />
            <Input label={tr('Height in cm (optional)')} keyboardType="numeric" value={height} onChangeText={setHeight} />
            <Button title={tr('Record as alive')} disabled={busy} onPress={() => check(t, true)} />
            <Button quiet title={tr('Record as dead')} disabled={busy} onPress={() => check(t, false)} />
          </>}
        </Card>
      ))}
    </Screen>
  );
}

export function Inspections({ back }: { back: () => void }) {
  const projects = useCached<{ id: string; name: string }[]>('/projects');
  const [open, setOpen] = useState('');
  if (open) return <Trees projectId={open} back={() => setOpen('')} />;
  return (
    <Screen title={tr('Projects')} back={back} note={projects.note} loading={projects.loading} onRefresh={projects.reload}>
      {projects.data?.map((p) => <Card key={p.id} title={p.name} lines={['Open tree inspections (project team only)']} onPress={() => setOpen(p.id)} />)}
    </Screen>
  );
}
