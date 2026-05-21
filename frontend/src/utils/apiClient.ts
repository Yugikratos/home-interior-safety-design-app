import type { UserSession } from '../types';

export const SESSION_KEY = 'home-design-session';

export const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

type UserSessionToken = {
  token?: string;
};

type ResponseType = 'json' | 'blob';

let unauthorizedHandler: ((message: string) => void) | null = null;

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.status = status;
  }
}

export function setUnauthorizedHandler(handler: ((message: string) => void) | null) {
  unauthorizedHandler = handler;
}

export function saveSession(session: UserSession) {
  localStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

export function clearSession() {
  localStorage.removeItem(SESSION_KEY);
}

export function readSession(): UserSession | null {
  const saved = localStorage.getItem(SESSION_KEY);
  if (!saved) return null;

  try {
    const session = JSON.parse(saved) as UserSession;
    return session.token ? session : null;
  } catch {
    clearSession();
    return null;
  }
}

function getAuthToken() {
  const saved = localStorage.getItem(SESSION_KEY);
  if (!saved) return '';

  try {
    const session = JSON.parse(saved) as UserSessionToken;
    return session.token ?? '';
  } catch {
    return '';
  }
}

export function getAuthHeaders(): HeadersInit {
  const token = getAuthToken();
  return token ? { Authorization: `Bearer ${token}` } : {};
}

function messageFromErrorBody(error: unknown, fallback: string) {
  if (typeof error === 'object' && error !== null) {
    const body = error as { error?: string; fields?: Record<string, string> };
    if (body.fields && Object.keys(body.fields).length > 0) {
      return Object.entries(body.fields).map(([field, message]) => `${field}: ${message}`).join(', ');
    }
    return body.error ?? fallback;
  }
  return fallback;
}

function friendlyStatusMessage(status: number, fallback: string) {
  if (status === 401) return 'Session expired. Please login again.';
  if (status === 403) return 'You do not have permission to perform this action.';
  if (status === 404) return 'The requested item could not be found.';
  if (status >= 500) return 'Server error. Please try again in a moment.';
  return fallback;
}

export async function fetchWithAuth<T>(path: string, options: RequestInit = {}, responseType: ResponseType = 'json'): Promise<T> {
  const token = getAuthToken();
  if (import.meta.env.DEV) {
    console.debug('[api]', { endpoint: path, hasToken: Boolean(token) });
  }

  if (!token) {
    const message = 'Please login again';
    unauthorizedHandler?.(message);
    throw new ApiError(message, 401);
  }

  const headers: HeadersInit = {
    ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    ...options.headers,
    Authorization: `Bearer ${token}`
  };
  const response = await fetch(`${API_URL}${path}`, { ...options, headers });

  if (!response.ok) {
    const fallback = friendlyStatusMessage(response.status, 'Request failed');
    const error = await response.json().catch(() => ({ error: response.statusText }));
    const message = messageFromErrorBody(error, fallback);
    const finalMessage = response.status === 401 ? friendlyStatusMessage(response.status, message) : message;
    if (response.status === 401) {
      unauthorizedHandler?.(finalMessage);
    }
    throw new ApiError(finalMessage, response.status);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  if (responseType === 'blob') {
    return response.blob() as Promise<T>;
  }

  return response.json() as Promise<T>;
}

export async function fetchJson<T>(path: string, options: RequestInit = {}): Promise<T> {
  if (import.meta.env.DEV) {
    console.debug('[api]', { endpoint: path, hasToken: false });
  }

  const headers: HeadersInit = {
    ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    ...options.headers
  };
  const response = await fetch(`${API_URL}${path}`, { ...options, headers });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: response.statusText }));
    throw new ApiError(messageFromErrorBody(error, friendlyStatusMessage(response.status, 'Request failed')), response.status);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}
