import type { ApiErrorPayload } from '../types/api';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api';
const TOKEN_KEY = 'clearledger_jwt';

export class ApiError extends Error {
  status: number;
  code: string;
  fieldErrors?: Record<string, string> | null;

  constructor(payload: ApiErrorPayload) {
    super(payload.message || 'Request failed');
    this.status = payload.status;
    this.code = payload.code || 'API_ERROR';
    this.fieldErrors = payload.fieldErrors;
  }
}

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setStoredToken(token: string | null): void {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

interface RequestOptions {
  method?: string;
  body?: unknown;
  headers?: Record<string, string>;
  skipAuth?: boolean;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const token = getStoredToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
  };
  if (!options.skipAuth && token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(`${API_BASE}${path}`, {
    method: options.method || 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });

  if (response.status === 401 && !options.skipAuth) {
    setStoredToken(null);
    window.dispatchEvent(new CustomEvent('clearledger:unauthorized'));
  }

  if (!response.ok) {
    let errPayload: ApiErrorPayload = {
      status: response.status,
      message: `Request failed with status ${response.status}`,
    };
    try {
      const json = await response.json();
      errPayload = {
        status: response.status,
        code: json.code || json.error,
        message: json.message || errPayload.message,
        fieldErrors: json.fieldErrors,
      };
    } catch {
      // keep default
    }
    throw new ApiError(errPayload);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

export const api = {
  get: <T>(path: string) => apiRequest<T>(path),
  post: <T>(path: string, body?: unknown, headers?: Record<string, string>) =>
    apiRequest<T>(path, { method: 'POST', body, headers }),
  patch: <T>(path: string, body?: unknown) =>
    apiRequest<T>(path, { method: 'PATCH', body }),
};
