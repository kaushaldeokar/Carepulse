import { useState } from 'react';
import { api, CHANNELS, TEMPLATES } from '../api.js';
import { usePoll } from '../hooks.js';
import { Badge, Card, ErrorLine } from '../ui.jsx';

const DEMO = [
  { channel: 'SMS', templateId: 'appointment_reminder_sms', waitSeconds: 0 },
  { channel: 'EMAIL', templateId: 'appointment_reminder_email', waitSeconds: 10 },
  { channel: 'PUSH', templateId: 'appointment_reminder_push', waitSeconds: 10 },
];

export default function Campaigns({ setCampaignId, setTab, notify }) {
  const campaigns = usePoll(() => api('/api/campaigns'), 4000);
  const [name, setName] = useState('Appointment reminder');
  const [steps, setSteps] = useState(DEMO);

  const update = (i, patch) => setSteps(steps.map((s, idx) => (idx === i ? { ...s, ...patch } : s)));
  const setChannel = (i, channel) => update(i, { channel, templateId: TEMPLATES[channel][0] });

  const create = async (andSchedule) => {
    try {
      const c = await api('/api/campaigns', {
        method: 'POST',
        body: { name, type: 'APPOINTMENT', steps: steps.map((s) => ({ ...s, waitSeconds: Number(s.waitSeconds) })) },
      });
      if (andSchedule) {
        await api(`/api/campaigns/${c.id}/schedule`, { method: 'POST' });
        notify('Campaign scheduled. Watch it in the Live view.');
        setCampaignId(c.id);
        setTab('live');
      } else {
        notify('Campaign saved as DRAFT');
      }
      campaigns.refresh();
    } catch (e) {
      notify(e.message, 'err');
    }
  };

  const schedule = async (c) => {
    try {
      await api(`/api/campaigns/${c.id}/schedule`, { method: 'POST' });
      notify('Scheduled. Watch it in the Live view.');
      setCampaignId(c.id);
      setTab('live');
    } catch (e) {
      notify(e.message, 'err');
    }
  };

  return (
    <>
      <Card
        title="Build a campaign"
        hint="A journey is a list of steps. “Wait” is the delay before that step (seconds; use 10 for demos, a real campaign would use hours)."
      >
        <input className="wide" value={name} onChange={(e) => setName(e.target.value)} placeholder="campaign name" />
        {steps.map((s, i) => (
          <div className="step" key={i}>
            <span className="step-no">{i + 1}</span>
            <select value={s.channel} onChange={(e) => setChannel(i, e.target.value)}>
              {CHANNELS.map((c) => <option key={c}>{c}</option>)}
            </select>
            <select value={s.templateId} onChange={(e) => update(i, { templateId: e.target.value })}>
              {TEMPLATES[s.channel].map((t) => <option key={t}>{t}</option>)}
            </select>
            <label>
              wait <input type="number" min="0" value={s.waitSeconds} onChange={(e) => update(i, { waitSeconds: e.target.value })} /> s
            </label>
            <button className="small ghost" onClick={() => setSteps(steps.filter((_, idx) => idx !== i))} disabled={steps.length === 1}>
              remove
            </button>
          </div>
        ))}
        <div className="row">
          <button className="ghost" onClick={() => setSteps([...steps, { channel: 'SMS', templateId: TEMPLATES.SMS[0], waitSeconds: 10 }])}>
            + add step
          </button>
          <button className="ghost" onClick={() => setSteps(DEMO)}>reset to demo (SMS → 10s → Email → 10s → Push)</button>
          <span className="spacer" />
          <button className="ghost" onClick={() => create(false)}>Save as draft</button>
          <button onClick={() => create(true)}>Create &amp; schedule</button>
        </div>
        <p className="hint">
          Scheduling targets <strong>every patient</strong> who opted in to at least one channel in this campaign
          and is not on the suppression list.
        </p>
      </Card>

      <Card title="Campaigns" hint="DRAFT → SCHEDULED → RUNNING → COMPLETED">
        <ErrorLine error={campaigns.error} />
        {(campaigns.data || []).length === 0 ? (
          <p className="empty">No campaigns yet.</p>
        ) : (
          <table>
            <thead><tr><th>Name</th><th>Status</th><th>Steps</th><th /></tr></thead>
            <tbody>
              {campaigns.data.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.name}</strong><br /><small>{c.id.slice(0, 8)} · by {c.createdBy}</small></td>
                  <td><Badge value={c.status} /></td>
                  <td>
                    {c.steps.map((s) => (
                      <span className="chip" key={s.order}>
                        {s.order + 1}. {s.channel}{s.waitSeconds ? ` (+${s.waitSeconds}s)` : ''}
                      </span>
                    ))}
                  </td>
                  <td>
                    {c.status === 'DRAFT' && <button className="small" onClick={() => schedule(c)}>Schedule</button>}{' '}
                    <button className="small ghost" onClick={() => { setCampaignId(c.id); setTab('live'); }}>Watch live</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
    </>
  );
}
