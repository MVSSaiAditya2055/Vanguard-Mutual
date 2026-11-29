const ORIGIN = typeof window !== 'undefined' ? window.location.origin : 'http://localhost:8080';

// Empty string uses same-origin relative paths (proxied by Vite on :5173 in dev
// and by Nginx in Docker/production). Set VITE_API_URL to target a direct gateway URL.
export const API_URL = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '');
export const DISPLAY_API_URL = API_URL || ORIGIN;

export const GATEWAY_ROUTES = [
  { service: 'AUTH-SERVICE', prefix: '/AUTH-SERVICE/auth/**', port: 8081 },
  { service: 'POLICY-SERVICE', prefix: '/POLICY-SERVICE/policies/**', port: 8082 },
  { service: 'CLAIM-SERVICE', prefix: '/CLAIM-SERVICE/claims/**', port: 8083 },
  { service: 'SETTLEMENT-SERVICE', prefix: '/SETTLEMENT-SERVICE/settlements/**', port: 8084 },
];

let onUnauthorized = null;

export function setUnauthorizedHandler(handler) {
  onUnauthorized = handler;
}

export async function apiRequest(path, { method = 'GET', body, token, signal } = {}) {
  const headers = {
    'Content-Type': 'application/json',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal,
    });
  } catch (networkError) {
    if (networkError.name === 'AbortError') throw networkError;
    throw new Error(`Cannot reach API Gateway (${DISPLAY_API_URL}). Make sure the backend services are running.`);
  }

  const text = await response.text();
  let payload = null;
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch {
      payload = { message: text };
    }
  }

  if (response.status === 401 && !path.startsWith('/AUTH-SERVICE/auth/')) {
    if (onUnauthorized) onUnauthorized();
    throw new Error('Your session has expired. Please sign in again.');
  }

  if (!response.ok || payload?.status === 'error') {
    const err = new Error(payload?.message || `Request failed (${response.status})`);
    err.status = response.status;
    err.payload = payload;
    throw err;
  }

  return payload;
}

export const authApi = {
  login: (credentials) => apiRequest('/AUTH-SERVICE/auth/login', { method: 'POST', body: credentials }),
  register: (data) => apiRequest('/AUTH-SERVICE/auth/register', { method: 'POST', body: data }),
};

export const policiesApi = {
  list: (token) => apiRequest('/POLICY-SERVICE/policies', { token }),
  get: (id, token) => apiRequest(`/POLICY-SERVICE/policies/${id}`, { token }),
  create: (data, token) => apiRequest('/POLICY-SERVICE/policies', { method: 'POST', body: data, token }),
  update: (id, data, token) => apiRequest(`/POLICY-SERVICE/policies/${id}`, { method: 'PUT', body: data, token }),
  remove: (id, token) => apiRequest(`/POLICY-SERVICE/policies/${id}`, { method: 'DELETE', token }),
};

export const claimsApi = {
  list: (token) => apiRequest('/CLAIM-SERVICE/claims', { token }),
  get: (id, token) => apiRequest(`/CLAIM-SERVICE/claims/${id}`, { token }),
  submit: (data, token) => apiRequest('/CLAIM-SERVICE/claims', { method: 'POST', body: data, token }),
  approve: (id, token) => apiRequest(`/CLAIM-SERVICE/claims/${id}/approve`, { method: 'POST', token }),
  reject: (id, token) => apiRequest(`/CLAIM-SERVICE/claims/${id}/reject`, { method: 'POST', token }),
};

export const settlementsApi = {
  list: (token) => apiRequest('/SETTLEMENT-SERVICE/settlements', { token }),
  get: (id, token) => apiRequest(`/SETTLEMENT-SERVICE/settlements/${id}`, { token }),
  create: (data, token) => apiRequest('/SETTLEMENT-SERVICE/settlements', { method: 'POST', body: data, token }),
  pay: (id, token) => apiRequest(`/SETTLEMENT-SERVICE/settlements/${id}/pay`, { method: 'POST', token }),
};
