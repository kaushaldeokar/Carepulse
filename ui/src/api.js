let token = localStorage.getItem('cp_token');

export const isLoggedIn = () => Boolean(token);

export function logout() {
  token = null;
  localStorage.removeItem('cp_token');
  window.dispatchEvent(new Event('cp-logout'));
}

export async function login(username, password) {
  const res = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  if (!res.ok) throw new Error(res.status === 401 ? 'Wrong username or password' : `Login failed (HTTP ${res.status})`);
  token = (await res.json()).token;
  localStorage.setItem('cp_token', token);
}

/** Calls the CarePulse API with the JWT attached. Throws Error(message) using the API's {"error"} body. */
export async function api(path, { method = 'GET', body } = {}) {
  const res = await fetch(path, {
    method,
    headers: {
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (res.status === 401) {
    logout();
    throw new Error('Session expired, please log in again');
  }
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) throw new Error(data?.error || `HTTP ${res.status}`);
  return data;
}

export const CHANNELS = ['SMS', 'EMAIL', 'PUSH', 'VOICE'];

// Template ids are files in src/main/resources/templates on the backend.
export const TEMPLATES = {
  SMS: ['appointment_reminder_sms', 'payment_due_sms'],
  EMAIL: ['appointment_reminder_email', 'payment_due_email'],
  PUSH: ['appointment_reminder_push'],
  VOICE: ['appointment_reminder_voice'],
};
