import { useState } from 'react';
import { api, CHANNELS } from '../api.js';
import { usePoll } from '../hooks.js';
import { Card, ErrorLine } from '../ui.jsx';

const rand = () => Math.random().toString(36).slice(2, 6);
const empty = { patientRef: '', firstName: '', lastName: '', email: '', phone: '', timezone: 'UTC' };

export default function Patients({ notify }) {
  const patients = usePoll(() => api('/api/patients'), 4000);
  const [form, setForm] = useState(empty);
  const [consents, setConsents] = useState({ SMS: true, EMAIL: true, PUSH: true, VOICE: false });

  const create = async (body) => {
    await api('/api/patients', { method: 'POST', body });
  };

  const submit = async (e) => {
    e.preventDefault();
    try {
      await create({
        ...form,
        consents: Object.fromEntries(CHANNELS.map((c) => [c, consents[c] ? 'OPT_IN' : 'OPT_OUT'])),
      });
      notify(`Created ${form.patientRef}`);
      setForm(empty);
      patients.refresh();
    } catch (err) {
      notify(err.message, 'err');
    }
  };

  const seed = async () => {
    const id = rand();
    const base = { lastName: 'Demo', phone: '+15550001111', timezone: 'UTC' };
    try {
      await create({ ...base, patientRef: `ada-${id}`, firstName: 'Ada', email: 'ada@example.com',
        consents: { SMS: 'OPT_IN', EMAIL: 'OPT_IN', PUSH: 'OPT_IN' } });
      await create({ ...base, patientRef: `bob-${id}`, firstName: 'Bob', email: 'bob@example.com',
        consents: { SMS: 'OPT_OUT', EMAIL: 'OPT_IN', PUSH: 'OPT_IN' } });
      await create({ ...base, patientRef: `flaky-${id}`, firstName: 'Fay', email: 'fail@example.com',
        consents: { SMS: 'OPT_IN', EMAIL: 'OPT_IN', PUSH: 'OPT_IN' } });
      notify('Seeded ada (all opted in), bob (SMS opted out), flaky (email always fails)');
      patients.refresh();
    } catch (err) {
      notify(err.message, 'err');
    }
  };

  const toggle = async (p, channel) => {
    const next = p.consents[channel] === 'OPT_IN' ? 'OPT_OUT' : 'OPT_IN';
    try {
      await api(`/api/preferences/${p.patientRef}`, { method: 'PUT', body: { consents: { [channel]: next } } });
      patients.refresh();
    } catch (err) {
      notify(err.message, 'err');
    }
  };

  const suppress = async (ref, on) => {
    try {
      if (on) await api('/api/suppressions', { method: 'POST', body: { patientRef: ref, reason: 'UI demo' } });
      else await api(`/api/suppressions/${ref}`, { method: 'DELETE' });
      notify(on ? `${ref} is now on the suppression list` : `${ref} removed from the suppression list`);
    } catch (err) {
      notify(err.message, 'err');
    }
  };

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  return (
    <>
      <Card
        title="Patients"
        hint="Click a channel chip to flip consent. A channel without OPT_IN is never used for that patient."
        right={<button onClick={seed}>Seed 3 demo patients</button>}
      >
        <ErrorLine error={patients.error} />
        {(patients.data || []).length === 0 ? (
          <p className="empty">No patients yet. Try “Seed 3 demo patients”.</p>
        ) : (
          <table>
            <thead>
              <tr><th>Reference</th><th>Timezone</th>{CHANNELS.map((c) => <th key={c}>{c}</th>)}<th>Suppression list</th></tr>
            </thead>
            <tbody>
              {patients.data.map((p) => (
                <tr key={p.patientRef}>
                  <td><strong>{p.patientRef}</strong></td>
                  <td>{p.timezone}</td>
                  {CHANNELS.map((c) => (
                    <td key={c}>
                      <button className={`chip consent ${(p.consents[c] || 'none').toLowerCase()}`} onClick={() => toggle(p, c)}>
                        {p.consents[c] === 'OPT_IN' ? '✓ in' : p.consents[c] === 'OPT_OUT' ? '✗ out' : '– none'}
                      </button>
                    </td>
                  ))}
                  <td>
                    <button className="small" onClick={() => suppress(p.patientRef, true)}>Add</button>{' '}
                    <button className="small ghost" onClick={() => suppress(p.patientRef, false)}>Remove</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>

      <Card
        title="Add a patient"
        hint="Name, email and phone are encrypted (AES-GCM) before they reach the database. Tip: an email or phone containing “fail” makes the mock provider reject every message, so you can watch retries and the dead-letter table."
      >
        <form className="grid" onSubmit={submit}>
          <input required placeholder="patientRef (e.g. p-100)" value={form.patientRef} onChange={set('patientRef')} />
          <input required placeholder="first name" value={form.firstName} onChange={set('firstName')} />
          <input placeholder="last name" value={form.lastName} onChange={set('lastName')} />
          <input type="email" placeholder="email" value={form.email} onChange={set('email')} />
          <input placeholder="phone" value={form.phone} onChange={set('phone')} />
          <input placeholder="timezone (e.g. Asia/Kolkata)" value={form.timezone} onChange={set('timezone')} />
          <div className="checks">
            {CHANNELS.map((c) => (
              <label key={c}>
                <input type="checkbox" checked={consents[c]} onChange={(e) => setConsents({ ...consents, [c]: e.target.checked })} />
                {c}
              </label>
            ))}
          </div>
          <button type="submit">Create patient</button>
        </form>
      </Card>
    </>
  );
}
