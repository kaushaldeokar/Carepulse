import { Card } from '../ui.jsx';

const PIPELINE = [
  ['Schedule', 'Staff schedules a campaign. Status and a to-do note (outbox row) are saved in ONE transaction.'],
  ['Outbox worker', 'Every 1s: reads the note, finds patients who opted in and are not suppressed, creates one journey each.'],
  ['Scheduler', 'Every 5s: finds journeys whose next step is due and processes them one at a time, with a row lock.'],
  ['Pre-send checks', 'Consent? Suppression list? Quiet hours? Each can skip the step, stop the journey, or delay it.'],
  ['Send', 'Idempotency key blocks duplicates. The channel adapter decrypts contact data, fills the template, calls the (mock) provider, retrying 3×.'],
  ['Result', 'Delivered, or parked in the dead-letter table. The journey moves on to the next step or completes.'],
  ['Patient acts', 'POST /api/actions stops the patient’s journeys and credits the message that worked.'],
];

const STEPS = [
  ['patients', '1. Patients', 'Click “Seed 3 demo patients”: ada (all opted in), bob (SMS opted out), flaky (email always fails).'],
  ['campaigns', '2. Campaign', 'Keep the demo steps (SMS → 10s → Email → 10s → Push) and press “Create & schedule”.'],
  ['live', '3. Watch', 'Within ~5s each journey sends its first message. Bob’s SMS is skipped (no consent). Flaky’s email fails.'],
  ['live', '4. Act', 'Click “Patient acted” on ada right after her SMS: her journey becomes SUPPRESSED and no more messages go out.'],
  ['reports', '5. Reports', 'See conversion, and who went dark (messages received, never acted).'],
  ['dlq', '6. Dead letters', 'Replay flaky’s failed email. It fails again because the address is still bad. That is correct.'],
];

export default function Learn({ setTab }) {
  return (
    <>
      <Card
        title="What problem does CarePulse solve?"
        hint="Clinics message patients (SMS, email, push) to get appointments confirmed or bills paid."
      >
        <ul className="plain">
          <li>Patients get nagged on every channel <em>even after they already confirmed</em>.</li>
          <li>Opted-out patients and 2am texts damage trust.</li>
          <li>Providers fail; servers crash; duplicates go out.</li>
          <li>Staff cannot see which patients ignore everything, or whether a campaign worked.</li>
        </ul>
        <p>
          <strong>CarePulse</strong> gives each patient their own <em>journey</em> through a campaign, checks consent
          and quiet hours before every send, retries failures, <em>stops the journey the moment the patient acts</em>,
          and reports conversion and drop-offs.
        </p>
      </Card>

      <Card title="How a message travels" hint="Everything runs in one Spring Boot app with PostgreSQL. No message broker.">
        <div className="pipeline">
          {PIPELINE.map(([t, d], i) => (
            <div className="pipe" key={t}>
              <div className="pipe-no">{i + 1}</div>
              <strong>{t}</strong>
              <p>{d}</p>
            </div>
          ))}
        </div>
      </Card>

      <Card title="Try it in 6 clicks" hint="Use the tabs in order. Click a step to jump there.">
        <ol className="try">
          {STEPS.map(([tab, t, d]) => (
            <li key={t} onClick={() => setTab(tab)}>
              <strong>{t}</strong> <span>{d}</span>
            </li>
          ))}
        </ol>
      </Card>

      <Card title="Words you will see">
        <dl className="glossary">
          <dt>Journey</dt><dd>One patient’s progress through one campaign (which step, when next).</dd>
          <dt>Consent (OPT_IN / OPT_OUT)</dt><dd>Whether a patient allows messages on a channel. No OPT_IN, no message.</dd>
          <dt>Suppression list</dt><dd>“Do not contact” list. Journeys for these patients stop.</dd>
          <dt>Quiet hours</dt><dd>21:00–08:00 in the patient’s timezone: SMS/push/voice wait until morning (disabled in demo mode).</dd>
          <dt>Idempotency key</dt><dd>Unique ID per message (campaign:patient:step:attempt). The database refuses duplicates.</dd>
          <dt>Outbox</dt><dd>A to-do note saved together with the change so work is never lost if the app crashes.</dd>
          <dt>Retry / Dead letter</dt><dd>Failed sends retry 3 times, then wait in a table for staff to replay.</dd>
          <dt>Conversion</dt><dd>Share of journeys where the patient acted.</dd>
        </dl>
      </Card>
    </>
  );
}
