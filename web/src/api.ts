const BASE = import.meta.env.VITE_API_URL ?? '';
let accessToken: string | null = null;
let refreshing: Promise<boolean> | null = null;
let onSignedOut: () => void = () => {};

export const setSignedOutHandler = (fn: () => void) => { onSignedOut = fn; };

export class ApiError extends Error {
  constructor(public status: number, message: string) { super(message); }
}

async function raw(path: string, init: RequestInit) {
  const headers = new Headers(init.headers);
  if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`);
  if (typeof init.body === 'string') headers.set('Content-Type', 'application/json');
  return fetch(`${BASE}/api/v1${path}`, { ...init, headers, credentials: 'include' });
}

/** Only one refresh may be in flight: the server treats a reused refresh token as theft. */
export function refreshSession(): Promise<boolean> {
  if (refreshing) return refreshing;
  const attempt = new Promise<boolean>((resolve) => {
    // The lock serialises refreshes across tabs as well as within this one.
    navigator.locks.request('gv-refresh', async () => {
      const res = await raw('/auth/refresh', { method: 'POST' });
      if (res.ok) accessToken = (await res.json()).accessToken;
      resolve(res.ok);
    }).catch(() => resolve(false));
  }).finally(() => { refreshing = null; });
  refreshing = attempt;
  return attempt;
}

export async function api<T = void>(path: string, method = 'GET', body?: unknown): Promise<T> {
  const init: RequestInit = { method, body: body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body) };
  let res = await raw(path, init);
  if (res.status === 401 && !path.startsWith('/auth/')) {
    if (await refreshSession()) res = await raw(path, init);
    else onSignedOut();
  }
  if (!res.ok) {
    const problem = await res.json().catch(() => null);
    throw new ApiError(res.status, problem?.detail ?? `Request failed (${res.status})`);
  }
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export async function signIn(path: '/auth/login' | '/auth/register' | '/auth/google', body: unknown) {
  const res = await api<{ accessToken: string }>(path, 'POST', body);
  accessToken = res.accessToken;
}

export async function signOut() {
  await api('/auth/logout', 'POST').catch(() => {});
  accessToken = null;
}

export async function fetchBlob(path: string): Promise<Blob> {
  let res = await raw(path, {});
  if (res.status === 401 && (await refreshSession())) res = await raw(path, {});
  if (!res.ok) throw new ApiError(res.status, 'Could not load file');
  return res.blob();
}
