import { api } from '../api.js';
import { usePoll, useNow } from '../hooks.js';
import { Badge, Card, ErrorLine, countdown, fmtTime, narrate } from '../ui.jsx';

function Tile({ label, value, tone }) {
  return (
    <div className={`tile ${tone || ''}`}>
      <div className="tile-value">{value}</div>
      <div className="tile-label">{label}</div>
    </div>
  );
}

export default function Live({ campaignId, setCampaignId, notify }) {
  const now = useNow();
  const campaigns = usePoll(() => api('/api/campaigns'), 5000);
  const query = campaignId ? `?campaignId=${campaignId}` : '';
  const journeys = usePoll(() => api(`/api/journeys${query}`), 2000, [campaignId]);
  const stats = usePoll(
    () => (campaignId ? api(`/api/analytics/campaigns/${campaignId}`) : Promise.resolve(null)),
    2000,
    [campaignId],
  );

  const act = async (patientRef) => {
    try {
      const r = await api('/api/actions', {
        method: 'POST',
        body: { patientRef, actionType: 'APPOINTMENT_CONFIRMED', referenceId: 'ui-demo' },
      });
      notify(`${patientRef} confirmed. ${r.suppressedJourneys} journey(s) stopped.`);
      journeys.refresh();
      stats.refresh();
    } catch (e) {
      notify(e.message, 'err');
    }
  };

  const s = stats.data;
  const rows = journeys.data || [];

  return (
    <>
      <Card
        title="Live journeys"
        hint="Updates every 2 seconds. The scheduler runs every 5s, so a step can take up to 5s to fire after it is due."
        right={
          <select value={campaignId} onChange={(e) => setCampaignId(e.target.value)}>
            <option value="">All campaigns</option>
            {(campaigns.data || []).map((c) => (
              <option key={c.id} value={c.id}>
                {c.name} ({c.status})
              </option>
            ))}
          </select>
        }
      >
        <ErrorLine error={journeys.error} />
        {s && (
          <div className="tiles">
            <Tile label="journeys" value={s.totalJourneys} />
            {Object.entries(s.journeysByState).map(([k, v]) => (
              <Tile key={k} label={k.toLowerCase()} value={v} tone={`t-${k.toLowerCase()}`} />
            ))}
            <Tile label="messages" value={Object.values(s.messagesByStatus).reduce((a, b) => a + b, 0)} />
            <Tile label="conversion" value={`${Math.round(s.conversionRate * 100)}%`} tone="t-completed" />
          </div>
        )}
        {rows.length === 0 ? (
          <p className="empty">No journeys yet. Create patients, create a campaign, then schedule it.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Patient</th>
                <th>State</th>
                <th>Progress</th>
                <th>Next step</th>
                <th>Messages sent</th>
                <th>What is happening</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {rows.map((j) => (
                <tr key={j.id}>
                  <td><strong>{j.patientRef}</strong></td>
                  <td><Badge value={j.state} /></td>
                  <td>
                    <div className="bar">
                      <div style={{ width: `${(Math.min(j.currentStep, j.totalSteps) / j.totalSteps) * 100}%` }} />
                    </div>
                    <small>{Math.min(j.currentStep, j.totalSteps)} / {j.totalSteps}</small>
                  </td>
                  <td>{countdown(j, now)}</td>
                  <td>
                    {j.messages.length === 0 && <small>none yet</small>}
                    {j.messages.map((m) => (
                      <span key={m.id} className={`chip m-${m.status.toLowerCase()}`} title={fmtTime(m.createdAt)}>
                        {m.channel} · {m.status}{m.attempt > 1 ? ` (try ${m.attempt})` : ''}
                      </span>
                    ))}
                  </td>
                  <td className="narr">{narrate(j)}</td>
                  <td>
                    <button
                      className="small"
                      onClick={() => act(j.patientRef)}
                      title="Simulates the patient confirming their appointment"
                    >
                      Patient acted
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
      <Card title="How to read this">
        <ul className="legend">
          <li><Badge value="ACTIVE" /> due now, being processed</li>
          <li><Badge value="WAITING" /> waiting for the next step's delay (or quiet hours)</li>
          <li><Badge value="COMPLETED" /> every step handled</li>
          <li><Badge value="SUPPRESSED" /> stopped: patient acted, or on the suppression list</li>
          <li><span className="chip m-delivered">DELIVERED</span> sent ok · <span className="chip m-acted">ACTED</span> patient acted after this message · <span className="chip m-dead_lettered">DEAD_LETTERED</span> failed after 3 tries</li>
        </ul>
      </Card>
    </>
  );
}
