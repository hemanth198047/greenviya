import { useState } from 'react';
import { Alert, Image, Text } from 'react-native';
import { api } from '../api';
import { newRef, record, useCached } from '../offline';
import { Button, Card, Chips, Input, Screen, nice, takePhoto, useAction, useTheme } from '../ui';
import { t } from '../i18n';
import { Gallery } from './Personal';

interface Garden { id: string; name: string; gardenType: string; sunlight: string; role: string; plantCount: number }
interface Plant { id: string; nickname: string; commonName: string | null; status: string }
interface Species { id: string; commonName: string }
interface Passport {
  plant: Plant & { scientificName: string | null; gardenName: string; toxicityNote: string | null };
  schedules: { id: string; careType: string; nextDue: string }[];
  events: { id: string; eventType: string; occurredAt: string; note: string | null }[];
}

function NotesEditor({ id }: { id: string }) {
  const saved = useCached<{ nickname: string; locationNote: string | null; notes: string | null; version: number }>(`/plants/${id}/notes`);
  const [draft, setDraft] = useState<{ nickname: string; notes: string }>();
  const { message, busy, run } = useAction();
  if (!saved.data) return null;
  const value = draft ?? { nickname: saved.data.nickname, notes: saved.data.notes ?? '' };
  return (
    <>
      <Input label={t('Nickname')} value={value.nickname} onChangeText={(nickname) => setDraft({ ...value, nickname })} maxLength={100} />
      <Input label={t('Notes')} value={value.notes} onChangeText={(notes) => setDraft({ ...value, notes })} maxLength={4000} />
      {!!message && <Card title={message} lines={[]} />}
      <Button title={t('Save notes')} disabled={busy || !draft || !value.nickname.trim()} onPress={() => run(async () => {
        const how = await record({ ref: newRef(), path: `/plants/${id}/notes`, label: `Notes for ${value.nickname}`,
          body: { nickname: value.nickname.trim(), notes: value.notes || null, locationNote: saved.data!.locationNote, baseVersion: saved.data!.version } });
        if (how === 'queued') return t('Saved on this phone; it will be sent later.');
        setDraft(undefined);
        await saved.reload();
        return 'Recorded.';
      })} />
    </>
  );
}

function ManagePlant({ plant, done, removed }: { plant: Passport['plant']; done: () => void; removed: () => void }) {
  const [status, setStatus] = useState(plant.status);
  const { message, busy, run } = useAction();
  return (
    <>
      <Chips values={['ACTIVE', 'HARVESTED', 'LOST', 'GIVEN_AWAY']} value={status} onChange={setStatus} />
      {!!message && <Card title={message} />}
      <Button quiet title={t('Save status')} disabled={busy || status === plant.status} onPress={() => run(async () => {
        const { data } = { data: await api<{ plant: Record<string, unknown> }>(`/plants/${plant.id}`) };
        await api(`/plants/${plant.id}`, 'PUT', { ...data.plant, status });
        done();
        return t('Saved');
      })} />
      <Button quiet title={t('Delete plant')} onPress={() => Alert.alert(t('Delete plant'), `${plant.nickname}. ${t('This cannot be undone.')}`, [{ text: t('Cancel') },
        { text: t('Delete'), style: 'destructive', onPress: () => { void run(async () => { await api(`/plants/${plant.id}`, 'DELETE'); removed(); }); } }])} />
    </>
  );
}

function ManageGarden({ garden, removed }: { garden: Garden; removed: () => void }) {
  const [name, setName] = useState(garden.name);
  const { message, busy, run } = useAction();
  return (
    <>
      <Input label={t('Garden name')} value={name} onChangeText={setName} maxLength={100} />
      {!!message && <Card title={message} />}
      <Button quiet title={t('Rename garden')} disabled={busy || !name.trim() || name === garden.name} onPress={() => run(async () => {
        const current = await api<Record<string, unknown>>(`/gardens/${garden.id}`);
        await api(`/gardens/${garden.id}`, 'PUT', { ...current, name: name.trim() });
        return t('Saved');
      })} />
      {garden.role === 'OWNER' && <Button quiet title={t('Delete garden')} onPress={() => Alert.alert(t('Delete garden'), `${garden.name}. ${t('All its plants are deleted too. This cannot be undone.')}`, [{ text: t('Cancel') },
        { text: t('Delete'), style: 'destructive', onPress: () => { void run(async () => { await api(`/gardens/${garden.id}`, 'DELETE'); removed(); }); } }])} />}
    </>
  );
}

function PlantView({ id, canEdit, back }: { id: string; canEdit: boolean; back: () => void }) {
  const c = useTheme();
  const p = useCached<Passport>(`/plants/${id}`);
  const [kind, setKind] = useState('WATER');
  const [note, setNote] = useState('');
  const [preview, setPreview] = useState('');
  const { message, busy, run } = useAction();
  const plant = p.data?.plant;
  return (
    <Screen title={plant?.nickname ?? 'Plant'} back={back} note={message || p.note} loading={p.loading} onRefresh={p.reload}>
      {plant && <Card title={plant.commonName ?? 'Species not set'} lines={[plant.scientificName, plant.gardenName, plant.toxicityNote && `Safety: ${plant.toxicityNote}`]} />}
      {p.data?.schedules.map((s) => <Card key={s.id} title={nice(s.careType)} lines={[`Next on ${s.nextDue}`]} />)}
      {canEdit && plant && <>
        <NotesEditor id={id} />
        <Chips values={['WATER', 'FERTILIZE', 'PRUNE', 'REPOT', 'INSPECT', 'FLOWERING', 'NOTE']} value={kind} onChange={setKind} />
        <Input label={t('Note (optional)')} value={note} onChangeText={setNote} maxLength={1000} />
        <Button title={t('Record')} disabled={busy} onPress={() => run(async () => {
          const ref = newRef();
          const how = await record({ ref, path: `/plants/${id}/events`, label: `${nice(kind)} ${plant.nickname}`, body: { eventType: kind, note: note.trim() || null, occurredAt: new Date().toISOString(), clientRef: ref } });
          setNote('');
          if (how === 'queued') return t('Saved on this phone; it will be sent later.');
          await p.reload();
          return 'Recorded.';
        })} />
        <Button title={t('Take a photo')} disabled={busy} onPress={() => run(async () => {
          const uri = await takePhoto();
          if (!uri) return;
          setPreview(uri);
          const how = await record({ ref: newRef(), path: `/plants/${id}/photos`, label: `Photo of ${plant.nickname}`, body: {}, photo: uri });
          return how === 'sent' ? 'Photo added to the timeline.' : 'Photo saved on this phone; it will be sent later.';
        })} />
        {!!preview && <Image source={{ uri: preview }} accessibilityLabel={t('Last photo taken')} style={{ width: '100%', height: 220, borderRadius: 16 }} />}
      </>}
      {canEdit && plant && <ManagePlant plant={plant} done={p.reload} removed={back} />}
      <Gallery plantId={id} canEdit={canEdit} />
      <Text style={{ color: c.ink, fontSize: 18, fontWeight: '600' }}>{t('History')}</Text>
      {p.data?.events.slice(0, 30).map((e) => <Card key={e.id} title={nice(e.eventType)} lines={[e.occurredAt.slice(0, 10), e.note]} />)}
    </Screen>
  );
}

function GardenView({ garden, back }: { garden: Garden; back: () => void }) {
  const plants = useCached<Plant[]>(`/gardens/${garden.id}/plants`);
  const species = useCached<Species[]>('/species');
  const [open, setOpen] = useState('');
  const [name, setName] = useState('');
  const [find, setFind] = useState('');
  const [chosen, setChosen] = useState<Species>();
  const { message, busy, run } = useAction();
  const canEdit = garden.role !== 'VIEWER';
  if (open) return <PlantView id={open} canEdit={canEdit} back={() => setOpen('')} />;
  const matches = find.trim().length > 1 ? species.data?.filter((s) => s.commonName.toLowerCase().includes(find.trim().toLowerCase())).slice(0, 5) : [];
  return (
    <Screen title={garden.name} back={back} note={message || plants.note} loading={plants.loading} onRefresh={plants.reload}>
      {plants.data?.map((p) => <Card key={p.id} title={p.nickname} lines={[p.commonName ?? 'Species not set']} onPress={() => setOpen(p.id)} />)}
      {canEdit && <>
        <Input label={t('New plant nickname')} value={name} onChangeText={setName} maxLength={100} />
        <Input label={chosen ? `Species: ${chosen.commonName}` : t('Search species (optional)')} value={find} onChangeText={setFind} />
        {matches?.map((s) => <Button key={s.id} quiet title={s.commonName} onPress={() => { setChosen(s); setFind(''); }} />)}
        <Button title={t('Add plant')} disabled={busy || !name.trim()} onPress={() => run(async () => {
          await api(`/gardens/${garden.id}/plants`, 'POST', { nickname: name.trim(), speciesId: chosen?.id ?? null, status: 'ACTIVE' });
          setName('');
          setChosen(undefined);
          await plants.reload();
        })} />
        <ManageGarden garden={garden} removed={back} />
      </>}
    </Screen>
  );
}

export function Gardens() {
  const gardens = useCached<Garden[]>('/gardens');
  const [open, setOpen] = useState<Garden>();
  const [name, setName] = useState('');
  const [type, setType] = useState('BALCONY');
  const [sun, setSun] = useState('PARTIAL');
  const { message, busy, run } = useAction();
  if (open) return <GardenView garden={open} back={() => { setOpen(undefined); void gardens.reload(); }} />;
  return (
    <Screen title={t('My Garden')} note={message || gardens.note} loading={gardens.loading} onRefresh={gardens.reload}>
      {gardens.data?.map((g) => <Card key={g.id} title={g.name} lines={[`${nice(g.gardenType)} · ${nice(g.sunlight)} sun · ${g.plantCount} plant(s)`]} onPress={() => setOpen(g)} />)}
      <Input label={t('New garden name')} value={name} onChangeText={setName} maxLength={100} />
      <Chips values={['BALCONY', 'INDOOR', 'TERRACE', 'KITCHEN', 'COMMUNITY']} value={type} onChange={setType} />
      <Chips values={['LOW', 'PARTIAL', 'FULL']} value={sun} onChange={setSun} />
      <Button title={t('Create garden')} disabled={busy || !name.trim()} onPress={() => run(async () => {
        await api('/gardens', 'POST', { name: name.trim(), gardenType: type, sunlight: sun });
        setName('');
        await gardens.reload();
      })} />
    </Screen>
  );
}
