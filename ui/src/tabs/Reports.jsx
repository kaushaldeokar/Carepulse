import { useState } from 'react';
import { api } from '../api.js';
import { usePoll } from '../hooks.js';
import { Card, ErrorLine, fmtTime } from '../ui.jsx';

function Bars({ data }) {
  const entries = Object.entries(data || {});
  const max = Math.max(1, ...entries.map(([, v]) => v));
  if (entries.length === 0) return <p className="empty">Nothing yet.</p>;
  return (
    <div className="bars">
      {entries.map(([k, v]) => (
        <div className="bar-row" key={k}>
          <span>{k}</span>
          <div className="bar"><div style={{ width: `${(v / max) * 100}%` }} /></div>
          <strong>{v}</strong>
        </div>
      ))}
    </div>
  );
}

export default function Reports({ campaignId, setCampaignId }) {
  const [minTouches, setMinTouches] = useState(2);
  const campaigns = usePoll(() => api('/api/campaigns'), 5000);
  const stats = usePoll(
    () => (campaignId ? api(`/api/analytics/campaigns/${campaignId}`) : Promise.resolve(null)),
    3000,
    [campaignId],
  );
  const drops = usePoll(() => api(`/api/analytics/drop-offs?minTouches=${minTouches}`), 3000, [minTouches]);
  const s = stats.data;

  return (
    <>
      <Card
        title="Campaign conversion"
        hint="Conversion = journeys where the patient acted ÷ all journeys. A message is marked ACTED when the patient acts after receiving it."
        right={
          <select value={campaignId} onChange={(e) => setCampaignId(e.target.value)}>
            <option value="">choose a campaign…</option>
            {(campaigns.data || []).map((c) => <option key={c.id} value={c.id}>{c.name} ({c.status})</option>)}
          </select>
        }
      >
        <ErrorLine error={stats.error} />
        {!s ? (
          <p className="empty">Choose a campaign.</p>
        ) : (
          <div className="cols">
            <div>
              <div className="big">{Math.round(s.conversionRate * 100)}%</div>
              <small>{s.convertedJourneys} of {s.totalJourneys} journeys converted</small>
            </div>
            <div><h4>Journeys by state</h4><Bars data={s.journeysByState} /></div>
            <div><h4>Messages by status</h4><Bars data={s.messagesByStatus} /></div>
          </div>
        )}
      </Card>

      <Card
        title="Who went dark?"
        hint="Patients who received at least N delivered messages and never acted. These are the ones staff should call."
        right={
          <label>
            min messages{' '}
            <input type="number" min="1" value={minTouches} onChange={(e) => setMinTouches(Math.max(1, Number(e.target.value)))} />
          </label>
        }
      >
        <ErrorLine error={drops.error} />
        {(drops.data || []).length === 0 ? (
          <p className="empty">Nobody yet. Run a campaign with 3 steps and don’t click “Patient acted”.</p>
        ) : (
          <table>
            <thead><tr><th>Patient</th><th>Messages</th><th>First</th><th>Last</th><th>Campaign</th></tr></thead>
            <tbody>
              {drops.data.map((d, i) => (
                <tr key={i}>
                  <td><strong>{d.patientRef}</strong></td>
                  <td>{d.touches}</td>
                  <td>{fmtTime(d.firstTouchAt)}</td>
                  <td>{fmtTime(d.lastTouchAt)}</td>
                  <td><small>{d.campaignId.slice(0, 8)}</small></td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
    </>
  );
}
