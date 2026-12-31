import { api } from '../api.js';
import { usePoll } from '../hooks.js';
import { Card, ErrorLine, fmtTime } from '../ui.jsx';

export default function DeadLetters({ notify }) {
  const list = usePoll(() => api('/api/dlq'), 3000);

  const replay = async (id) => {
    try {
      const r = await api(`/api/dlq/${id}/replay`, { method: 'POST' });
      notify(
        r.status === 'DELIVERED'
          ? `Replay worked: delivered on attempt ${r.attempt}`
          : `Replay failed again (attempt ${r.attempt}); a new dead letter was created`,
        r.status === 'DELIVERED' ? 'ok' : 'err',
      );
      list.refresh();
    } catch (e) {
      notify(e.message, 'err');
    }
  };

  return (
    <Card
      title="Dead letters"
      hint="A message lands here after 3 failed provider attempts (1s then 2s backoff). Replay re-sends it as attempt + 1 with a new idempotency key. It only succeeds if the cause is fixed (e.g. correct the patient's email)."
    >
      <ErrorLine error={list.error} />
      {(list.data || []).length === 0 ? (
        <p className="empty">
          Empty. Create a patient whose email contains “fail”, then schedule an EMAIL campaign to see one appear.
        </p>
      ) : (
        <table>
          <thead><tr><th>When</th><th>Channel</th><th>Reason</th><th>Status</th><th /></tr></thead>
          <tbody>
            {list.data.map((d) => (
              <tr key={d.id}>
                <td>{fmtTime(d.createdAt)}</td>
                <td>{d.channel}</td>
                <td>{d.reason}</td>
                <td>{d.replayedAt ? `replayed ${fmtTime(d.replayedAt)}` : 'waiting for replay'}</td>
                <td>{!d.replayedAt && <button className="small" onClick={() => replay(d.id)}>Replay</button>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </Card>
  );
}
