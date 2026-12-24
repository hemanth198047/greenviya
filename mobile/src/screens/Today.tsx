import { useState } from 'react';
import { Text } from 'react-native';
import { api } from '../api';
import { newRef, record, useCached } from '../offline';
import { Button, Card, Input, Screen, nice, today, useAction, useTheme } from '../ui';
import { t as tr } from '../i18n';

interface Due { scheduleId: string; plantName: string; gardenName: string; careType: string; dueOn: string; advice: string | null }
interface Task { id: string; title: string; dueOn: string; completedAt: string | null }

export function Today() {
  const c = useTheme();
  const due = useCached<Due[]>('/care/due');
  const tasks = useCached<Task[]>('/tasks');
  const [title, setTitle] = useState('');
  const [done, setDone] = useState<string[]>([]);
  const { message, busy, run } = useAction();
  const reload = () => { void due.reload(); void tasks.reload(); };
  return (
    <Screen title={tr('Today')} note={message || due.note} loading={due.loading} onRefresh={reload}>
      {due.data?.filter((d) => !done.includes(d.scheduleId)).map((d) => (
        <Card key={d.scheduleId} title={`${nice(d.careType)} ${d.plantName}`} lines={[`${d.gardenName} · due ${d.dueOn}`, d.advice]}>
          <Button title={tr('Done')} disabled={busy} onPress={() => run(async () => {
            const ref = newRef();
            const how = await record({ ref, path: `/care/schedules/${d.scheduleId}/complete`, label: `${nice(d.careType)} ${d.plantName}`, body: { soil: d.careType === 'WATER' ? 'OK' : null, clientRef: ref } });
            setDone([...done, d.scheduleId]);
            if (how === 'queued') return tr('Saved on this phone; it will be sent later.');
            await due.reload();
          })} />
        </Card>
      ))}
      {due.data?.length === 0 && <Text style={{ color: c.muted }}>{tr('No plant care due.')}</Text>}
      <Text style={{ color: c.ink, fontSize: 18, fontWeight: '600' }}>{tr('My tasks')}</Text>
      {tasks.data?.filter((t) => !t.completedAt).map((t) => (
        <Card key={t.id} title={t.title} lines={[`due ${t.dueOn}`]}>
          <Button title={tr('Done')} disabled={busy} onPress={() => run(async () => {
            const how = await record({ ref: newRef(), path: `/tasks/${t.id}/complete`, label: t.title, body: {} });
            if (how === 'queued') return tr('Saved on this phone; it will be sent later.');
            await tasks.reload();
          })} />
        </Card>
      ))}
      <Input label={tr('New task for today')} value={title} onChangeText={setTitle} maxLength={200} />
      <Button title={tr('Add task')} disabled={busy || !title.trim()} onPress={() => run(async () => {
        await api('/tasks', 'POST', { title: title.trim(), dueOn: today() });
        setTitle('');
        await tasks.reload();
      })} />
    </Screen>
  );
}
