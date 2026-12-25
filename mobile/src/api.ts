import * as SecureStore from 'expo-secure-store';

const BASE = process.env.EXPO_PUBLIC_API_URL ?? 'http://10.0.2.2:8080';
const KEY = 'gv_refresh';
let access: string | null = null;
let refreshing: Promise<boolean> | null = null;

/** The server answered and refused. Any other error means it could not be reached. */
export class ApiError extends Error {
  constructor(public status: number, message: string) { super(message); }
}

async function send(path: string, method: string, body?: unknown) {
  const form = body instanceof FormData;
  return fetch(`${BASE}/api/v1${path}`, {
    method,
    headers: {
      ...(form ? {} : { 'Content-Type': 'application/json' }), 'X-Client': 'mobile',
      ...(access ? { Authorization: `Bearer ${access}` } : {}),
    },
    body: body === undefined ? undefined : form ? body : JSON.stringify(body),
  });
}

async function refuse(res: Response): Promise<never> {
  throw new ApiError(res.status, (await res.json().catch(() => null))?.detail ?? `Request failed (${res.status})`);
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

/** A picture that needs the signed-in person's token. */
export const picture = (path: string) => ({ uri: `${BASE}/api/v1${path}`, headers: { Authorization: `Bearer ${access}` } });

export const hasSession = async () => !!(await SecureStore.getItemAsync(KEY));

export async function signIn(path: '/auth/login' | '/auth/register', body: unknown) {
  const res = await send(path, 'POST', body);
  if (!res.ok) await refuse(res);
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
  if (res.status === 401 && !path.startsWith('/auth/') && (await restore())) res = await send(path, method, body);
  if (!res.ok) await refuse(res);
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
