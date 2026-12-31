// Run: k6 run loadtest/k6/dispatch.js   (BASE_URL, STAFF_USER, STAFF_PASSWORD are overridable via -e)
// Posts 1000 patient actions, mixes in analytics reads, and schedules one campaign so the
// scheduler is sending messages while the API is under load.
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const PATIENTS = 50;

export const options = {
  scenarios: {
    actions: { executor: 'shared-iterations', vus: 20, iterations: 1000, maxDuration: '2m' },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<1000'],
  },
};

function jsonHeaders(token) {
  return { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` } };
}

export function setup() {
  const login = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ username: __ENV.STAFF_USER || 'staff', password: __ENV.STAFF_PASSWORD || 'staff-password' }),
    { headers: { 'Content-Type': 'application/json' } });
  check(login, { 'login ok': (r) => r.status === 200 });
  const token = login.json('token');

  const run = Date.now();
  for (let i = 0; i < PATIENTS; i++) {
    http.post(`${BASE}/api/patients`, JSON.stringify({
      patientRef: `load-${run}-${i}`, firstName: 'Load', lastName: `Patient${i}`,
      email: `load${i}@example.com`, phone: `+1555000${String(i).padStart(4, '0')}`,
      consents: { SMS: 'OPT_IN', EMAIL: 'OPT_IN' },
    }), jsonHeaders(token));
  }

  const campaign = http.post(`${BASE}/api/campaigns`, JSON.stringify({
    name: `load-${run}`, type: 'APPOINTMENT',
    steps: [{ channel: 'SMS', templateId: 'appointment_reminder_sms', waitSeconds: 0 },
            { channel: 'EMAIL', templateId: 'appointment_reminder_email', waitSeconds: 5 }],
  }), jsonHeaders(token));
  http.post(`${BASE}/api/campaigns/${campaign.json('id')}/schedule`, null, jsonHeaders(token));

  return { token, run, campaignId: campaign.json('id') };
}

export default function (data) {
  const patientRef = `load-${data.run}-${Math.floor(Math.random() * PATIENTS)}`;
  const res = http.post(`${BASE}/api/actions`,
    JSON.stringify({ patientRef, actionType: 'APPOINTMENT_CONFIRMED', referenceId: `appt-${__ITER}` }),
    jsonHeaders(data.token));
  check(res, { 'action recorded': (r) => r.status === 201 });

  if (__ITER % 10 === 0) {
    const a = http.get(`${BASE}/api/analytics/campaigns/${data.campaignId}`, jsonHeaders(data.token));
    check(a, { 'analytics ok': (r) => r.status === 200 });
    const d = http.get(`${BASE}/api/analytics/drop-offs`, jsonHeaders(data.token));
    check(d, { 'drop-offs ok': (r) => r.status === 200 });
  }
}
