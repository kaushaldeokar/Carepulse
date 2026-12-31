import { api } from '../api.js';
import { usePoll } from '../hooks.js';
import { Card, ErrorLine } from '../ui.jsx';

export default function Audit() {
  const list = usePoll(() => api('/api/audit'), 3000);
  return (
    <Card
      title="Audit log"
      hint="Every staff change is recorded in the same database transaction as the change itself, so there is never a change without a record."
    >
      <ErrorLine error={list.error} />
      {(list.data || []).length === 0 ? (
        <p className="empty">No changes recorded yet.</p>
      ) : (
        <table>
          <thead><tr><th>Time</th><th>Who</th><th>Action</th><th>Entity</th></tr></thead>
          <tbody>
            {list.data.map((a) => (
              <tr key={a.id}>
                <td>{new Date(a.occurredAt).toLocaleString()}</td>
                <td>{a.actor}</td>
                <td><code>{a.action}</code></td>
                <td>{a.entityType} <small>{String(a.entityId).slice(0, 12)}</small></td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </Card>
  );
}
