# CarePulse

Patient messaging and campaign orchestration in one Spring Boot app. Staff define a multi-step journey
(SMS, wait, email, wait, push). CarePulse walks each patient through it, respects consent and quiet hours,
**stops the moment the patient acts**, tracks every message, and lists patients who went dark after 2+ touches.

> Portfolio project, **not HIPAA compliant**. It uses HIPAA-relevant patterns (encrypted PII columns, audit log,
> log redaction, ids-only events). Providers are mocked; no real Twilio/SendGrid keys.

**Contents:** [Start here (plain English)](#0-start-here-plain-english) · [Problem](#1-the-problem) · [Run](#2-run-it) · [Architecture](#3-architecture) ·
[End-to-end flow](#4-end-to-end-flow) · [Journey logic](#5-journey-logic) · [Data model](#6-data-model) ·
[Worked example](#7-worked-example-with-data) · [Failure handling](#8-failure-handling) ·
[Developer guide](#9-developer-guide) · [Interview guide](#10-interview-guide) · [Limitations](#11-known-limitations)

---

## 0. Start here (plain English)

### The story

A clinic wants patients to **confirm their appointment**. Staff don't want to text everyone once and hope, so they
plan a *journey* for each patient:

> Day 1: send an SMS. If no reply, wait 10 seconds (a day in real life), then send an email. Still nothing? Send a push notification.

Real-life problems with that plan:

| Problem | Example | How CarePulse solves it |
|---|---|---|
| Patients get nagged after they already acted | Ada confirms after the SMS, then still gets the email and push | The moment she confirms (`POST /api/actions`), her journey is **suppressed**: no more messages |
| Messages go to people who said no | Bob opted out of SMS | **Consent check**: a channel is used only with an explicit OPT_IN, otherwise that step is skipped |
| Texts at 2am | Patient is in another timezone | **Quiet hours check**: message is delayed until 08:00 local time |
| The provider (Twilio etc.) is down | SMS fails | **Retry** 3 times, then park it in a **dead-letter** table staff can **replay** |
| Server crashes or runs twice, patient gets two texts | Crash recovery re-sends | **Idempotency key**: the database refuses a second copy of the same message |
| Staff can't see who is ignoring everything | 3 messages, no reply | **Drop-off report** lists them so a human can call |
| Nobody knows if the campaign worked | | **Conversion rate** per campaign |
| Private data leaks | Phone numbers in logs or DB dump | Encrypted columns, redacted logs, audit trail |

### Glossary (every term used in this project)

**Business words**

| Term | Meaning |
|---|---|
| **Campaign** | One outreach plan, e.g. "Appointment reminder". It has a name and an ordered list of steps. |
| **Step** | One message in the plan: which channel, which template, how long to wait before it. |
| **Channel** | The way a message travels: SMS, EMAIL, PUSH (phone notification), VOICE (call). |
| **Template** | Message text with blanks, e.g. `Hi {{firstName}}, please confirm...`. The blanks are filled per patient. |
| **Journey** | One patient's walk through one campaign (their own progress: which step, when next). |
| **Consent / OPT_IN / OPT_OUT** | Whether the patient allows messages on a channel. No OPT_IN means no message. |
| **Suppression list** | A "do not contact" list (e.g. patient asked to stop, or is flagged). Journeys for these patients end. |
| **Quiet hours** | Times we don't send sounds (21:00-08:00 patient-local). We delay instead of dropping. |
| **Patient action** | The patient did the thing we wanted: confirmed an appointment, paid a bill. |
| **Conversion rate** | Share of journeys where the patient acted (acted / total). |
| **Drop-off** | Patient got 2+ messages and never acted: needs a human call. |
| **PII / PHI** | Personal / health information (name, phone, email). Must be protected. |

**Technical words**

| Term | Plain meaning | Where here |
|---|---|---|
| **Spring Boot** | Java framework that gives us a web server, database access, security, scheduling out of the box | the whole app |
| **REST API / endpoint** | URLs like `POST /api/campaigns` that other programs (or curl) call | `*Controller` classes |
| **JWT** | A signed "ticket" returned after login. You send it with every request to prove who you are | `auth/` |
| **PostgreSQL / Flyway** | The database / the tool that creates its tables from `V1__init.sql` | `db/migration` |
| **Entity / Repository** | A Java class mapped to a table / the class that reads and writes it | `Patient`, `PatientRepository` |
| **Transaction** | A group of database changes that all succeed or all roll back. Nothing half-done | `@Transactional` |
| **Scheduler (`@Scheduled`)** | A loop that runs a method every N seconds | `JourneyScheduler`, `OutboxPublisher` |
| **Polling** | Repeatedly asking the database "is anything due?" instead of waiting to be told | both schedulers |
| **Outbox pattern** | Save "something must happen" as a row in the same transaction as the change, and let a worker process it later. Guarantees the event is never lost | `outbox_event` |
| **Idempotency / idempotency key** | Doing it twice has the same effect as once. A unique key (`campaign:patient:step:attempt`) per message makes the database reject duplicates | `message.idempotency_key` |
| **State machine** | A thing can only be in one of a few states and only move along allowed arrows | `JourneyStateMachine` |
| **Row lock (`FOR UPDATE`)** | "I'm editing this row, others wait." Stops two workers (or a worker and a patient action) colliding | `findForUpdate` |
| **Retry / backoff** | Try again after failure, waiting longer each time (1s, then 2s) | `MockProviderClient` |
| **Dead-letter queue (DLQ)** | A parking table for messages that still failed after retries, so they can be inspected and replayed | `dead_letter` |
| **Audit log** | A permanent record of who changed what | `audit_log` |
| **Encryption (AES-GCM)** | Scrambling data so a stolen database reveals nothing without the key | `PiiEncryptor` |
| **Log redaction** | Masking emails/phones before they are written to logs | `LogRedactionConverter` |
| **Mock provider** | A fake Twilio/SendGrid that pretends to send, so no real accounts are needed | `MockProviderClient` |
| **Metrics / Prometheus / Grafana** | Counters and gauges the app exposes / the tool that collects them / the tool that draws dashboards | `/actuator/prometheus` |
| **Docker Compose** | Starts the app, database, Prometheus and Grafana with one command | `docker-compose.yml` |
| **Testcontainers** | Tests that start a real throwaway Postgres in Docker | `src/test/.../integration` |
| **k6** | A load-testing tool that fires many requests to measure speed | `loadtest/k6` |
| **Design pattern** | A named, proven way of structuring code (State, Strategy, Factory...) | [docs/patterns.md](docs/patterns.md) |

### How it works in one paragraph

Staff create a campaign and **schedule** it. Scheduling saves the campaign status and a to-do note (the *outbox*
row) together. A worker reads the note, finds every patient who allows messages, and gives each one a **journey**
row ("you are on step 0, due now"). Every 5 seconds another worker looks for journeys that are due. For each it
runs the **checks** (consent, suppression list, quiet hours), builds the message, hands it to the right
**channel adapter**, records the result, and moves the journey to the next step with a new due time. When the
patient acts, their journeys are stopped. Everything is recorded in Postgres, so staff can ask "what happened?".

### The packages in simple words

Think of the app as a small post office:

| Package | Think of it as | What it does |
|---|---|---|
| `campaign` | The planning desk | Staff create and schedule campaigns. Also writes the to-do note (outbox) |
| `outbox` | The dispatcher who reads to-do notes | Turns a scheduled campaign into one journey per eligible patient |
| `journey` | The conveyor belt and rule checkers | Tracks each patient's progress, decides what happens next, runs the checks |
| `message` | The outgoing mail ledger | Records every message, its delivery events, and prevents duplicates |
| `channel` | The mail carriers | One adapter per channel; renders the template, decrypts the contact, calls the (mock) provider with retries |
| `action` | The "patient replied" desk | Records the action, stops the patient's journeys, credits the message that worked |
| `dlq` | The returned-mail shelf | Holds failed messages; staff can replay them |
| `analytics` | The reporting desk | Conversion rate and drop-off list |
| `preference` | The patient file | Patients and their consent per channel |
| `suppression` | The do-not-contact list | Patients who must not be messaged |
| `audit` | The security camera log | Records who did what |
| `auth` | The front door | Login and JWT checking |
| `common` | The toolbox | Encryption, metrics, error responses, log redaction |

### Follow one message through the code

1. `CampaignController` receives `POST /api/campaigns/{id}/schedule`.
2. `CampaignService.schedule` marks the campaign SCHEDULED and saves an outbox row (one transaction).
3. `OutboxPublisher` (runs every second) finds the row; `AudienceService` creates journeys.
4. `JourneyScheduler` (every 5s) finds due journeys; `JourneyProcessor` handles one at a time.
5. `PreSendCheckChain` runs `ConsentCheck`, `SuppressionCheck`, `QuietHoursCheck`.
6. `MessageDispatcher` checks the idempotency key, saves the message, calls the adapter (`SmsAdapter`...).
7. The adapter decrypts the phone/email, fills the template, calls `MockProviderClient` (retries on failure).
8. Result saved: DELIVERED, or DEAD_LETTERED plus a `dead_letter` row. The journey moves to its next step.
9. `ActionController` / `ActionService` stops the journey if the patient acts.

The detailed diagrams, data model and interview answers follow below.

---

## 1. The problem

1. Patients get the same reminder over SMS, email and push even after they confirmed.
2. Staff must notice by hand who ignored 2-3 messages.
3. No single view of whether a campaign worked, and providers fail, duplicate or lose messages.

CarePulse orchestrates one journey per patient per campaign, ends it on action, and reports conversion and drop-offs.

## 2. Run it

```bash
./scripts/gen-env.ps1         # Windows; on macOS/Linux: ./scripts/gen-env.sh
                              # writes .env with fresh random JWT_SECRET and PII_ENCRYPTION_KEY
                              # (or: cp .env.example .env and fill them in by hand)
docker compose up --build     # app :8080, Postgres :5432, Prometheus :9090, Grafana :3000 (admin/admin)
```

- Port 8080 busy? `APP_PORT=8088 docker compose up --build`.
- Without containerising the app: `docker compose up -d postgres`, then `mvn spring-boot:run`
  (dev-only default secrets live in `application.yml`; compose requires real ones from `.env`).
- Login: `POST /api/auth/login` (default `staff` / `staff-password`), then `Authorization: Bearer <token>`.
- **Web UI** (React): `docker compose up --build` also serves it at **http://localhost:5173** (`UI_PORT` to change).
  For local UI development run the backend, then `cd ui && npm install && npm run dev`
  (use `VITE_API_TARGET=http://localhost:8088 npm run dev` if the backend isn't on 8080).
- Demo walk-through: [docs/demo-script.md](docs/demo-script.md). API reference: [docs/api-contracts.md](docs/api-contracts.md).

### The UI in 1 minute

Log in, then follow the tabs left to right. Tab **0 · How it works** explains the problem and the pipeline;
the rest are live:

| Tab | What you can do / see |
|---|---|
| 1 · Patients | seed 3 demo patients (all opted in / SMS opted out / email always fails), flip consent, add to the suppression list |
| 2 · Campaigns | build a journey (channel, template, wait), save or create and schedule it |
| 3 · Live view | journeys refresh every 2s: state, progress, countdown to the next step, messages and a plain-English "what is happening"; **Patient acted** button stops a journey |
| 4 · Reports | conversion rate, journeys and messages by state, "who went dark" list |
| Dead letters | failed messages and a **Replay** button |
| Audit log | every staff change |

Fastest demo: Patients → *Seed 3 demo patients* → Campaigns → *Create & schedule* → Live view → click
*Patient acted* on ada after her first SMS.

## 3. Architecture

One deployable, one database, two in-process polling loops. No broker, no microservices.

```mermaid
flowchart LR
    staff["Staff / curl / Postman"] -->|"HTTP + JWT"| api

    subgraph app["carepulse (Spring Boot, one JVM)"]
        api["REST controllers<br/>campaign, action, preference,<br/>journey, analytics, dlq"]
        svc["Services (transactional)<br/>CampaignService, ActionService,<br/>PreferenceService, DlqService"]
        outbox["OutboxPublisher<br/>every 1s"]
        sched["JourneyScheduler<br/>every 5s"]
        chain["PreSendCheckChain<br/>consent, suppression, quiet hours"]
        disp["MessageDispatcher<br/>idempotency, DLQ"]
        adapters["Channel adapters<br/>SMS, Email, Push, Voice"]
        mock["MockProviderClient<br/>retry x3, 1s/2s backoff"]
        metrics["Micrometer metrics"]
        api --> svc
        outbox --> audience["AudienceService"]
        sched --> proc["JourneyProcessor<br/>one tx per journey"]
        proc --> chain
        proc --> disp
        disp --> adapters --> mock
    end

    svc --> pg[("PostgreSQL 15<br/>Flyway V1")]
    audience --> pg
    proc --> pg
    disp --> pg
    metrics -->|"/actuator/prometheus"| prom["Prometheus :9090"] --> graf["Grafana :3000"]
```

| Package | Responsibility |
|---|---|
| `campaign` | create, get, schedule campaigns (facade: validate, persist, outbox, audit in one tx) |
| `outbox` | outbox rows, publisher, audience resolution |
| `journey` | state machine, pre-send chain, scheduler, per-journey processor, lifecycle |
| `message` | message, delivery events, idempotency key, `MessageDispatcher` |
| `channel` | adapters, factory, templates, mock provider |
| `action` | patient actions: suppression and conversion attribution |
| `dlq` | dead letters and replay |
| `analytics` | conversion and drop-off SQL |
| `preference`, `suppression` | patients, consents, suppression list |
| `audit`, `auth`, `common` | audit log, JWT, PII encryption, metrics, log redaction, error handling |
| `ui/` (not Java) | React + Vite single-page app; talks only to `/api` (Vite or nginx proxies it to the backend) |

## 4. End-to-end flow

```mermaid
sequenceDiagram
    autonumber
    actor S as Staff
    participant API as CampaignService
    participant DB as PostgreSQL
    participant OP as OutboxPublisher (1s)
    participant AU as AudienceService
    participant JS as JourneyScheduler (5s)
    participant JP as JourneyProcessor
    participant MD as MessageDispatcher
    participant CH as Channel adapter + mock provider
    actor P as Patient

    S->>API: POST /api/campaigns/{id}/schedule
    API->>DB: campaign=SCHEDULED + outbox_event + audit_log (ONE transaction)
    OP->>DB: find unpublished events
    OP->>AU: process event (own tx, row lock)
    AU->>DB: consented, unsuppressed patients -> journey_instance (ACTIVE)
    OP->>DB: published_at = now (same tx)

    loop every 5s
        JS->>DB: ids where state in (ACTIVE, WAITING) and next_action_at <= now
        JS->>JP: process(journeyId) - own tx
        JP->>DB: SELECT ... FOR UPDATE (row lock, re-check due and live)
        JP->>JP: PreSendCheckChain -> PASS / SKIP / SUPPRESS / DEFER
        JP->>MD: dispatch(step, attempt 1)
        MD->>DB: idempotency key exists? if yes, stop
        MD->>DB: insert message (REQUESTED)
        MD->>CH: send(patient, step) - decrypt PII, render, deliver (retry x3)
        CH-->>MD: ok or failed
        MD->>DB: DELIVERED + SENT/DELIVERED events, or DEAD_LETTERED + dead_letter
        JP->>DB: advance current_step, next_action_at = now + next wait (WAITING) or COMPLETED
    end

    P->>API: POST /api/actions (APPOINTMENT_CONFIRMED)
    API->>DB: patient_action + lock journeys + latest message ACTED + journeys SUPPRESSED
    Note over JS,JP: Scheduler skips SUPPRESSED journeys, so no further steps are sent
```

## 5. Journey logic

### Journey states

Only these transitions are legal (`JourneyStateMachine`); anything else throws.

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: audience resolved
    ACTIVE --> WAITING: step sent, next step has a delay / quiet hours defer
    WAITING --> ACTIVE: due, scheduler picks it up
    ACTIVE --> COMPLETED: last step done
    WAITING --> COMPLETED
    ACTIVE --> SUPPRESSED: suppression list or patient action
    WAITING --> SUPPRESSED
    COMPLETED --> [*]
    SUPPRESSED --> [*]
```

### What happens to one due journey

```mermaid
flowchart TD
    A["Due journey picked by scheduler"] --> B["Lock row, re-check: live and due?"]
    B -->|no| Z["Return (another replica or an action got there first)"]
    B -->|yes| C{"Steps left?"}
    C -->|no| D["COMPLETED"]
    C -->|yes| E["PreSendCheckChain"]
    E --> F{"Consent OPT_IN for channel?"}
    F -->|no| G["SKIP_CHANNEL: advance now, nothing sent"]
    F -->|yes| H{"On suppression list?"}
    H -->|yes| I["SUPPRESSED"]
    H -->|no| J{"Quiet hours? (not email)"}
    J -->|yes| K["DEFER to local 08:00, WAITING"]
    J -->|no| L["Dispatch message"]
    L --> M{"More steps?"}
    M -->|yes| N["WAITING, next_action_at = now + next step wait"]
    M -->|no| D
```

Rules worth remembering:

- `waitSeconds` on a step is the delay **before** that step (first step usually 0).
- Checks run in `@Order`: consent, suppression, quiet hours. The first non-PASS result short-circuits.
- Quiet hours are 21:00-08:00 in the patient's timezone (invalid zone falls back to UTC).
- A campaign becomes `COMPLETED` when it has no ACTIVE/WAITING journeys left.

### Message lifecycle

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: row inserted (unique idempotency key)
    REQUESTED --> DELIVERED: provider ok (SENT + DELIVERED events)
    REQUESTED --> DEAD_LETTERED: 3 attempts failed (FAILED event + dead_letter row)
    DELIVERED --> ACTED: patient action attributed to latest delivered message
    DEAD_LETTERED --> [*]: staff replay creates a NEW message, attempt + 1
```

`READ` and `FAILED` exist in the enum for provider callbacks (see limitations); the mock provider only produces
the transitions shown.

## 6. Data model

```mermaid
erDiagram
    patient ||--o{ patient_consent : has
    patient ||--o{ journey_instance : "walks"
    patient ||--o{ patient_action : performs
    patient ||--o{ suppression_list : "may be on"
    campaign ||--|{ journey_step : defines
    campaign ||--o{ journey_instance : "spawns"
    journey_instance ||--o{ message : sends
    journey_step ||--o{ message : "is sent as"
    message ||--o{ delivery_event : emits
    message ||--o| dead_letter : "may fail into"

    patient {
        uuid id PK
        text patient_ref UK
        bytea first_name_enc
        bytea last_name_enc
        bytea email_enc
        bytea phone_enc
        text timezone
    }
    patient_consent {
        uuid patient_id FK
        text channel
        text status "OPT_IN or OPT_OUT"
    }
    campaign {
        uuid id PK
        text name
        text status "DRAFT SCHEDULED RUNNING COMPLETED"
        text created_by
        timestamptz scheduled_at
    }
    journey_step {
        uuid campaign_id FK
        int step_order
        text channel
        text template_id
        int wait_seconds
    }
    journey_instance {
        uuid campaign_id FK
        uuid patient_id FK
        int current_step
        text state
        timestamptz next_action_at
    }
    message {
        uuid journey_instance_id FK
        uuid step_id FK
        text idempotency_key UK
        text status
        int attempt
    }
    delivery_event {
        uuid message_id FK
        text event_type
    }
    dead_letter {
        uuid message_id FK
        text reason
        jsonb payload_json
        timestamptz replayed_at
    }
    patient_action {
        uuid patient_id FK
        text action_type
        text reference_id
    }
    suppression_list {
        uuid patient_id FK
        text reason
        timestamptz expires_at
    }
    outbox_event {
        text event_type
        text aggregate_id
        jsonb payload_json
        timestamptz published_at "NULL until processed"
    }
    audit_log {
        text actor
        text action
        text entity_type
        text entity_id
    }
```

Constraints that carry the design: `UNIQUE(message.idempotency_key)` (no duplicate sends),
`UNIQUE(campaign_id, patient_id)` (idempotent audience resolution), `UNIQUE(patient_id, channel)` on consent,
partial index on unpublished outbox rows, index on `(state, next_action_at)` for the scheduler.
`outbox_event` and `audit_log` are standalone (they reference entities by id text).

## 7. Worked example with data

Campaign `SMS (wait 0) -> EMAIL (wait 10s) -> PUSH (wait 10s)`; patients `demo-1` and `demo-2`, both opted in to all three.

| Time | Event | Rows after |
|---|---|---|
| t0 | `POST .../schedule` | `campaign.status=SCHEDULED`, 1 `outbox_event` (`published_at` NULL), 1 `audit_log` |
| t0+1s | outbox publisher | 2 `journey_instance` (ACTIVE, `current_step=0`, `next_action_at=now`); event published; campaign `RUNNING` |
| t0+5s | scheduler tick | per patient: `message` SMS `DELIVERED` (key `campaignId:demo-1:stepId:1`), 2 `delivery_event` (SENT, DELIVERED); journey `WAITING`, `current_step=1`, `next_action_at=now+10s` |
| t0+15s | tick | EMAIL messages; `current_step=2` |
| t0+25s | tick | PUSH messages; `current_step=3 >= steps` so journeys `COMPLETED`; campaign `COMPLETED` |
| any time | `POST /api/actions demo-1` | `patient_action` row; latest delivered message becomes `ACTED`; any live journey `SUPPRESSED` |

Real run (analytics endpoint after demo-1 acted, journeys already complete):
`messagesByStatus: {ACTED: 1, DELIVERED: 5}`, `convertedJourneys: 1 of 2` so `conversionRate: 0.5`, and
`/api/analytics/drop-offs` lists only `demo-2` (3 touches, no action). To see **suppression** rather than
attribution, record the action right after the SMS (before the 25s mark).

## 8. Failure handling

```mermaid
flowchart LR
    A["adapter.send"] --> B["MockProviderClient.deliver (@Retryable)"]
    B -->|"ok"| C["message DELIVERED"]
    B -->|"ProviderException"| R{"attempts left?"}
    R -->|yes| W["wait 1s, then 2s"] --> B
    R -->|no| D["SendResult.failed"]
    D --> E["message DEAD_LETTERED + dead_letter row + metric status=FAILED"]
    E --> F["journey still advances"]
    E --> G["POST /api/dlq/id/replay"]
    G --> H["dispatch attempt + 1 (new idempotency key)"]
    H -->|ok| I["dead_letter.replayed_at set"]
    H -->|fails again| J["new dead_letter row"]
```

| Failure | What happens |
|---|---|
| Provider error | retried 3 times (1s, 2s backoff), then dead letter; journey keeps moving |
| Crash after sending | tx rolls back with the message row; on retry the step is re-processed once. If a rewound step is reprocessed the idempotency key blocks a second send |
| Outbox handler throws | whole tx rolls back, event stays unpublished, retried next poll |
| One journey throws | logged, other journeys in the tick continue |
| Two schedulers / action vs scheduler | `PESSIMISTIC_WRITE` row lock; loser re-checks state under the lock |

Mock provider failure injection: destination containing `fail`, or `carepulse.provider.failure-rate`.

## 9. Developer guide

### Where to start reading

1. `campaign/CampaignService.schedule`: the outbox write.
2. `outbox/OutboxEventProcessor` then `AudienceService`: how journeys are born.
3. `journey/JourneyScheduler` then `JourneyProcessor`: the heart of the system.
4. `journey/PreSendCheckChain` and the three checks.
5. `message/MessageDispatcher`: idempotency, delivery events, dead letters.
6. `channel/AbstractChannelAdapter` and `MockProviderClient`.
7. `action/ActionService`: suppression and attribution.

### Configuration

| Property (env) | Default | Meaning |
|---|---|---|
| `carepulse.jwt.secret` (`JWT_SECRET`) | dev value | HMAC key, at least 32 bytes or startup fails |
| `carepulse.pii.encryption-key` (`PII_ENCRYPTION_KEY`) | dev value | AES key source (SHA-256 derived), at least 16 chars |
| `carepulse.auth.staff-username/password` (`CAREPULSE_STAFF_USER/PASSWORD`) | `staff` / `staff-password` | the single demo login |
| `carepulse.quiet-hours.enabled/start/end` (`QUIET_HOURS_ENABLED`) | `true` / 21:00 / 08:00 | compose `.env` sets `false` for demos |
| `carepulse.scheduler.journey-interval-ms`, `batch-size` | 5000, 100 | scheduler cadence and throughput cap |
| `carepulse.outbox.interval-ms`, `batch-size` | 1000, 50 | outbox cadence |
| `carepulse.provider.max-attempts`, `retry-delay-ms`, `retry-multiplier`, `failure-rate` | 3, 1000, 2, 0.0 | retry and failure injection |
| `carepulse.scheduling.enabled` | `true` | tests set `false` and drive schedulers by hand |

### Tests

```bash
mvn test      # 29 unit tests: state machine, checks, templates, encryption, redaction, CampaignService
mvn verify    # + 15 Testcontainers integration tests (needs Docker): full journey, idempotency,
              #   suppression, consent, drop-offs, DLQ retry timing and replay, JWT, validation, metrics
```

Integration tests share one Postgres container and truncate tables before each test.
`*IT` classes run via Failsafe in `verify`; unit tests via Surefire in `test`.

### Common extensions

| I want to... | Do this |
|---|---|
| Add a template | drop `src/main/resources/templates/<id>.txt` (`{{firstName}}`, `{{lastName}}`; email: first line is the subject) |
| Add a channel | add an enum value, a `@Component` extending `AbstractChannelAdapter` (the factory auto-registers it) |
| Add a pre-send rule | implement `PreSendCheck`, annotate `@Component @Order(n)`; return PASS, SKIP_CHANNEL, SUPPRESS or DEFER |
| Add an outbox event type | new constant in `OutboxEvent`, new `case` in `OutboxEventProcessor` |
| Change schema | new `V2__*.sql` Flyway migration (never edit V1) |
| Use Keycloak/OIDC | replace `JwtAuthFilter` with `oauth2ResourceServer(jwt)`, set the issuer URI, delete `AuthController`/`JwtService` |

### Observability

`/actuator/prometheus` exposes `carepulse_messages_sent_total{channel,status}`,
`carepulse_journeys_completed_total`, `carepulse_journeys_suppressed_total`, `carepulse_dead_letter_depth`,
`carepulse_journey_state{state}` and `carepulse_scheduler_run_seconds_*`. Alerts (`observability/alerts.yml`):
dead letters present, scheduler average over 10s for 5m. Grafana dashboard is provisioned from `observability/grafana`.

### Gotchas

- Entities use `@GeneratedValue(UUID)`: with assigned ids Spring Data would `merge` and hand back a different instance.
- Retries must live in a separate bean (`MockProviderClient`), or the `@Retryable` proxy is bypassed.
- Lock first, then act on fresh state: `ActionService` loads ids only, then `findForUpdate` each journey.
- The JVM timezone is pinned to UTC at startup (Postgres rejects legacy names like `Asia/Calcutta`).
- Integration tests that read metrics need `@AutoConfigureObservability`.

## 10. Interview guide

### 30-second pitch

"CarePulse orchestrates multi-step patient outreach. Each patient gets a journey that walks SMS, email, push with
delays, checks consent, suppression and quiet hours before every send, and stops the moment the patient acts.
It is one Spring Boot app on Postgres using an outbox, idempotency keys, retries with a dead-letter table and
row-level locking, and it reports conversion and who went dark."

### Pattern map (open the file when you mention it)

| Pattern | File |
|---|---|
| State | `journey/JourneyStateMachine.java` |
| Template Method | `channel/AbstractChannelAdapter.java` |
| Strategy + Factory | `channel/ChannelAdapter.java`, `ChannelAdapterFactory.java` |
| Facade | `campaign/CampaignService.java` |
| Outbox | `CampaignService.schedule`, `outbox/OutboxEventProcessor.java` |
| Idempotency key | `message/IdempotencyKey.java`, `MessageDispatcher.java` |
| Chain of Responsibility | `journey/PreSendCheckChain.java` |
| Retry + Dead letter | `channel/MockProviderClient.java`, `dlq/DlqService.java` |
| Audit | `audit/AuditService.java` |
| Polling observer | `journey/JourneyScheduler.java` |
| Pessimistic locking | `JourneyInstanceRepository.findForUpdate` |

More detail: [docs/patterns.md](docs/patterns.md), [docs/architecture.md](docs/architecture.md),
[docs/threat-model.md](docs/threat-model.md).

### Likely questions

**Why one service, not microservices?** A solo project I can finish, test and explain. Domain boundaries are
still visible as packages (campaign, journey, channel, action, analytics) and can be split later.

**Why no Kafka?** The core problem is a stateful, time-delayed per-patient workflow. Postgres rows with
`next_action_at` plus a poller give reliable handling without broker ops. Kafka becomes worthwhile for several
consumers, replay or much higher throughput.

**What is the outbox and why?** Scheduling writes the campaign status and an `outbox_event` in one transaction,
so there is no dual-write gap. A poller processes unpublished rows; `published_at` commits in the same
transaction as the side effects, so a failure rolls back and retries. Delivery is at-least-once, and audience
resolution is idempotent (`UNIQUE(campaign_id, patient_id)` plus an existence check).

**How do you avoid duplicate messages?** Three layers: a row lock per journey so only one worker advances it;
the key `campaignId:patientRef:stepId:attempt` with a unique constraint, checked before sending; and the
processing transaction, which rolls back message and journey changes together.

**Concurrency: scheduler vs patient action?** Both take `SELECT ... FOR UPDATE` on the journey. The loser waits,
re-reads the state and either skips (suppressed) or suppresses. A message can't be sent after the action commits.

**What if the provider is down?** `@Retryable` three attempts (1s, 2s). Then the message is `DEAD_LETTERED`, a
dead letter row is written, the metric `status=FAILED` increments, the dead-letter gauge alerts, and the journey
still advances. Staff replay with `attempt + 1` (new key). Replay skips consent and quiet-hours checks on purpose.

**How does suppression work?** Two mechanisms. A patient action suppresses live journeys immediately and marks
the latest delivered message `ACTED`. The suppression list, consent and quiet hours are checked before every send.

**How is conversion computed?** Distinct journeys with an `ACTED` message divided by total journeys (SQL in
`AnalyticsService`). Drop-offs: journeys with at least N delivered messages and no action since the first touch.

**How do you handle PII?** Name, email, phone are AES-256-GCM encrypted with a random IV and decrypted only in
the channel adapter. Logs are redacted, events carry ids only, APIs never return contact details, every staff
mutation writes an audit row in the same transaction. I say "designed with HIPAA-relevant patterns", never
"compliant".

**How does it scale?** Replicas are safe because of row locks. Throughput is bounded by batch size (100) per
5s tick and sequential processing; I measured about 526 msgs/min on a laptop. Next steps: `FOR UPDATE SKIP
LOCKED` batching, parallel workers, sends outside the lock, a real queue.

**What would you change with more time?** Provider callback endpoint (READ/CLICKED), outbox attempt cap, roles and
rate limiting, key rotation or KMS, suppression-list API, metrics for outbox lag, and moving provider calls
out of the transaction that holds the row lock.

**What are the trade-offs you made on purpose?** Quiet hours defer rather than drop; email exempt; missing
consent means no send; UUID columns instead of JPA relations; analytics in plain SQL; failed sends still advance
the journey so patients aren't stuck.

### Numbers you can quote (measured, see [docs/loadtest-results.md](docs/loadtest-results.md))

- 1000 actions via k6: 0% failures, about 43.6 iterations/s, p95 676 ms (laptop, full stack in Docker).
- 552 messages dispatched in 63 s (about 526/min), 0 dead letters. Mock provider, so delivery rate is not a
  provider claim. Do not quote anything you haven't re-run.

## 11. Known limitations

- Single shared staff account, no roles, no JWT revocation or login rate limiting.
- A poison outbox event is retried every second forever (no attempt cap).
- Provider callbacks (`parseCallback`) exist per adapter but have no endpoint, so `READ`/`CLICKED` never occur.
- No role model, so every suppression/consent change is made by the one staff user.
- Retries run inside the journey transaction, holding the row lock for up to about 3s.
- `/actuator/prometheus` is unauthenticated so Prometheus can scrape; restrict at the network layer.
- A campaign targets every opted-in patient in the database.
