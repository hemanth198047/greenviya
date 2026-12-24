import * as SecureStore from 'expo-secure-store';

const BASE = process.env.EXPO_PUBLIC_API_URL ?? 'http://10.0.2.2:8080';
const KEY = 'gv_refresh';
let access: string | null = null;
let refreshing: Promise<boolean> | null = null;

async function send(path: string, method: string, body?: unknown) {
  return fetch(`${BASE}/api/v1${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json', 'X-Client': 'mobile',
      ...(access ? { Authorization: `Bearer ${access}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

async function keep(res: Response) {
  const tokens = await res.json();
  access = tokens.accessToken;
  await SecureStore.setItemAsync(KEY, tokens.refreshToken);
}

/** One refresh at a time: the server revokes the session if a spent token is replayed. */
export function restore(): Promise<boolean> {
  refreshing ??= (async () => {
    const token = await SecureStore.getItemAsync(KEY);
    if (!token) return false;
    const res = await send('/auth/refresh', 'POST', { refreshToken: token });
    if (res.status === 401) await SecureStore.deleteItemAsync(KEY);
    if (!res.ok) return false;
    await keep(res);
    return true;
  })().finally(() => { refreshing = null; });
  return refreshing;
}

export async function login(email: string, password: string) {
  const res = await send('/auth/login', 'POST', { email, password });
  if (!res.ok) throw new Error((await res.json().catch(() => null))?.detail ?? 'Could not sign in');
  await keep(res);
}

export async function logout() {
  const refreshToken = await SecureStore.getItemAsync(KEY);
  await send('/auth/logout', 'POST', { refreshToken }).catch(() => {});
  await SecureStore.deleteItemAsync(KEY);
  access = null;
}

export async function api<T = void>(path: string, method = 'GET', body?: unknown): Promise<T> {
  let res = await send(path, method, body);
  if (res.status === 401 && (await restore())) res = await send(path, method, body);
  if (!res.ok) throw new Error((await res.json().catch(() => null))?.detail ?? `Request failed (${res.status})`);
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
