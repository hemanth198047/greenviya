import { t } from './i18n';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { File, Paths } from 'expo-file-system';
import { useCallback, useEffect, useState } from 'react';
import { ApiError, api } from './api';

// Lists are saved after each successful load. Records made without a connection are queued with a client
// reference, so the server stores each one once however many times it is sent.
export interface Pending {
  ref: string; path: string; body: Record<string, unknown>; label: string;
  photo?: string; photoPath?: string; problem?: string;
  /** POST unless the action is a PUT that is safe to repeat. */
  method?: string;
}
const QUEUE = 'gv:queue', CACHE = 'gv:cache:', OWNER = 'gv:owner';

export const newRef = () => `m-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;

export async function pending(): Promise<Pending[]> {
  try { return JSON.parse((await AsyncStorage.getItem(QUEUE)) ?? '[]') as Pending[]; } catch { return []; }
}
const save = (q: Pending[]) => AsyncStorage.setItem(QUEUE, JSON.stringify(q));

/** Copies a picture out of the camera's temporary folder so that it survives until it is sent. */
async function keepPhoto(uri: string, ref: string) {
  const target = new File(Paths.document, `${ref}.jpg`);
  await new File(uri).copy(target);
  return target.uri;
}

function photoForm(uri: string, ref: string) {
  const form = new FormData();
  form.append('file', { uri, name: 'photo.jpg', type: 'image/jpeg' } as unknown as Blob);
  form.append('clientRef', ref);
  return form;
}

async function deliver(item: Pending) {
  // A plant photo is the record itself; an observation is created first and its picture attached.
  if (item.photo && !item.photoPath) {
    await api(item.path, 'POST', photoForm(item.photo, item.ref));
    return;
  }
  const made = await api<{ id?: string } | undefined>(item.path, item.method ?? 'POST', item.body);
  if (item.photo && item.photoPath && made?.id) {
    try {
      await api(item.photoPath.replace('{id}', made.id), 'POST', photoForm(item.photo, item.ref));
    } catch (e) {
      // 400 here means this observation already has its photo from an earlier attempt.
      if (!(e instanceof ApiError && e.status === 400)) throw e;
    }
  }
}

const refused = (e: unknown) => e instanceof ApiError && e.status >= 400 && e.status < 500 && e.status !== 401 && e.status !== 429;

/** Sends now if possible, otherwise queues. A refusal by the server is thrown to the caller. */
export async function record(item: Pending): Promise<'sent' | 'queued'> {
  try {
    await deliver(item);
    return 'sent';
  } catch (e) {
    if (refused(e)) throw e;
    const photo = item.photo ? await keepPhoto(item.photo, item.ref) : undefined;
    await save([...(await pending()), { ...item, photo }]);
    return 'queued';
  }
}

/** Sends what is waiting. Refused items stay, marked, until the person discards them. */
export async function sync(): Promise<number> {
  for (const item of await pending()) {
    if (item.problem) continue;
    try {
      await deliver(item);
      await discard(item.ref);
    } catch (e) {
      if (!refused(e)) break;
      await save((await pending()).map((p) => (p.ref === item.ref ? { ...p, problem: (e as Error).message } : p)));
    }
  }
  return (await pending()).length;
}

/** For an edit refused because the record moved on: send it again over the current version. */
export async function overwrite(ref: string) {
  const item = (await pending()).find((p) => p.ref === ref);
  if (!item || item.body.baseVersion === undefined) return;
  const now = await api<{ version: number }>(item.path);
  await save((await pending()).map((p) => (p.ref === ref ? { ...p, problem: undefined, body: { ...p.body, baseVersion: now.version } } : p)));
  await sync();
}

export async function discard(ref: string) {
  const q = await pending();
  const item = q.find((p) => p.ref === ref);
  if (item?.photo) { try { new File(item.photo).delete(); } catch { /* already gone */ } }
  await save(q.filter((p) => p.ref !== ref));
}

export async function clearOffline() {
  for (const item of await pending()) await discard(item.ref);
  const keys = await AsyncStorage.getAllKeys();
  await AsyncStorage.multiRemove(keys.filter((k) => k.startsWith('gv:')));
}

/** Another account signing in on this phone must not see or send the previous one's data. */
export async function claim() {
  try {
    const { id } = await api<{ id: string }>('/me/id');
    const owner = await AsyncStorage.getItem(OWNER);
    if (owner && owner !== id) await clearOffline();
    await AsyncStorage.setItem(OWNER, id);
    return true;
  } catch {
    return false;
  }
}

/** Loads a list, falling back to the last saved copy when the server cannot be reached. */
export function useCached<T>(path: string) {
  const [data, setData] = useState<T>();
  const [note, setNote] = useState('');
  const [loading, setLoading] = useState(true);
  const load = useCallback(async () => {
    setLoading(true);
    try {
      const fresh = await api<T>(path);
      setData(fresh);
      setNote('');
      await AsyncStorage.setItem(CACHE + path, JSON.stringify(fresh));
    } catch (e) {
      const saved = e instanceof ApiError ? null : await AsyncStorage.getItem(CACHE + path);
      if (saved) { setData(JSON.parse(saved) as T); setNote(t('Offline: showing the saved copy.')); }
      else setNote(e instanceof ApiError ? e.message : 'Offline, and nothing saved for this yet.');
    } finally {
      setLoading(false);
    }
  }, [path]);
  useEffect(() => { void load(); }, [load]);
  return { data, note, loading, reload: load };
}
