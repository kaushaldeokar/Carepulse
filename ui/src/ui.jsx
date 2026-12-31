export function Badge({ value }) {
  return <span className={`badge b-${String(value).toLowerCase()}`}>{value}</span>;
}

export function Card({ title, hint, children, right }) {
  return (
    <section className="card">
      <header>
        <div>
          <h3>{title}</h3>
          {hint && <p className="hint">{hint}</p>}
        </div>
        {right}
      </header>
      {children}
    </section>
  );
}

export function ErrorLine({ error }) {
  return error ? <p className="error">⚠ {error}</p> : null;
}

export const fmtTime = (iso) => (iso ? new Date(iso).toLocaleTimeString() : '-');

/** Plain-English description of what a journey is doing right now. */
export function narrate(j) {
  const n = j.totalSteps;
  switch (j.state) {
    case 'COMPLETED':
      return `Finished all ${n} step(s).`;
    case 'SUPPRESSED':
      return 'Stopped early: the patient acted or is on the suppression list. No more messages.';
    case 'WAITING':
      return `Waiting before step ${j.currentStep + 1} of ${n}.`;
    default:
      return `Step ${j.currentStep + 1} of ${n} is due; the scheduler (every 5s) will run it next.`;
  }
}

export function countdown(j, now) {
  if (j.state === 'COMPLETED' || j.state === 'SUPPRESSED') return '-';
  const s = Math.round((new Date(j.nextActionAt).getTime() - now) / 1000);
  return s > 0 ? `in ${s}s` : 'due now';
}
