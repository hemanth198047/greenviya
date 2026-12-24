import { api, ApiError } from './api';
import type { Due } from './types';

// Offline care: the last due list and any completions made without a connection are kept in this browser.
// Each completion carries a client reference, so sending it twice records it once.
export interface Pending { scheduleId: string; body: { soil?: string; clientRef: string } }
const DUE = 'gv-due', QUEUE = 'gv-queue', OWNER = 'gv-owner';

function read<T>(key: string, fallback: T): T {
  try { return JSON.parse(localStorage.getItem(key) ?? '') as T; } catch { return fallback; }
}
function write(key: string, value: unknown) {
  try { localStorage.setItem(key, JSON.stringify(value)); } catch { /* storage full or blocked */ }
}

export const cachedDue = () => read<Due[]>(DUE, []);
export const pending = () => read<Pending[]>(QUEUE, []);
export const hasOfflineData = () => cachedDue().length > 0 || pending().length > 0;
export function enqueue(item: Pending) { write(QUEUE, [...pending(), item]); }
export function clearOffline() { [DUE, QUEUE, OWNER].forEach((k) => localStorage.removeItem(k)); }

/** Sends queued completions, then refreshes the saved list. Another account's data is discarded, never sent. */
export async function sync() {
  const { id } = await api<{ id: string }>('/me/id');
  if (read<string>(OWNER, id) !== id) clearOffline();
  write(OWNER, id);
  for (const item of pending()) {
    try {
      await api(`/care/schedules/${item.scheduleId}/complete`, 'POST', item.body);
    } catch (e) {
      // Keep it for later unless the server has definitely refused it.
      if (!(e instanceof ApiError) || e.status >= 500 || e.status === 401 || e.status === 429) return;
    }
    write(QUEUE, pending().filter((p) => p.body.clientRef !== item.body.clientRef));
  }
  write(DUE, await api<Due[]>('/care/due'));
}
