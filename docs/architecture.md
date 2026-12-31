# Architecture

One Spring Boot 3 / Java 17 application, one Postgres database. No broker, no microservices.

```
 curl / Postman --> carepulse :8080 (Spring Security JWT)
                      |-- REST controllers -> services (transactional)
                      |-- OutboxPublisher   @Scheduled 1s
                      |-- JourneyScheduler  @Scheduled 5s
                      '-- /actuator/prometheus --> Prometheus --> Grafana
                    PostgreSQL (Flyway V1__init.sql)
```

## Packages

| Package | Responsibility |
|---|---|
| `campaign` | create/get/schedule campaigns (facade: validate + persist + outbox + audit in one tx) |
| `outbox` | outbox rows, publisher, audience resolution |
| `journey` | state machine, pre-send chain, scheduler, per-journey processor |
| `message` | message + delivery events, idempotency key, `MessageDispatcher` |
| `channel` | adapters (template method), factory, templates, mock provider |
| `action` | patient actions -> suppression + attribution |
| `dlq` | dead letters and replay |
| `analytics` | conversion and drop-off queries (plain SQL via `JdbcTemplate`) |
| `preference`, `suppression` | patients, consents, suppression list |
| `audit`, `auth`, `common` | audit log, JWT, PII encryption, metrics, log redaction |

## Scheduling a campaign

1. `CampaignService.schedule` locks the campaign row, sets `SCHEDULED`, inserts an `outbox_event` - one tx.
2. `OutboxPublisher` finds unpublished ids; `OutboxEventProcessor` handles each in its own tx: it locks the
   row, `AudienceService` creates one `journey_instance` per eligible patient, and `published_at` is set. A
   failure rolls the whole thing back and the event is retried on the next poll.
3. Audience = opted in to at least one campaign channel and not on the suppression list.
   `UNIQUE(campaign_id, patient_id)` plus an existence check make resolution idempotent.

## Advancing a journey

`JourneyScheduler.tick` selects due ids (`state in ACTIVE/WAITING and next_action_at <= now`) and calls
`JourneyProcessor.process(id)` per journey in its **own transaction**. The processor takes a
`PESSIMISTIC_WRITE` row lock, re-checks the journey is still live and due, then:

| Pre-send result | Effect |
|---|---|
| PASS | dispatch message, advance; next step waits its `waitSeconds` (state WAITING) |
| SKIP_CHANNEL (no consent) | advance immediately, nothing sent |
| SUPPRESS (suppression list) | journey SUPPRESSED |
| DEFER (quiet hours) | `next_action_at` = local 08:00, state WAITING |

After the last step the journey is COMPLETED; when no live journeys remain the campaign becomes COMPLETED.
One journey failing never blocks others: exceptions are logged per journey.

## Sending

`MessageDispatcher.dispatch` computes `campaignId:patientRef:stepId:attempt`; if a message with that key exists
it returns it untouched. Otherwise it inserts the message (`UNIQUE(idempotency_key)`), calls the adapter and
writes `SENT` + `DELIVERED` events. The adapter decrypts PII, renders the template, and calls
`MockProviderClient.deliver`, which is `@Retryable` (3 attempts, 1s/2s backoff; the call sits in a separate bean
so the Spring proxy applies). When retries are exhausted the adapter returns a failure, the message becomes
`DEAD_LETTERED`, and a `dead_letter` row is written; the journey still advances.

Replay (`POST /api/dlq/{id}/replay`) dispatches again with `attempt + 1` (new key) and marks the dead letter
replayed; a second failure creates a new dead letter.

## Patient action

`ActionService.record` stores the action, locks each of the patient's journeys, marks the latest delivered
message `ACTED` (conversion attribution) and suppresses journeys still in flight. Because both the scheduler and
the action take the same row lock, a send can never interleave with a suppression.

## Concurrency and scaling

Row locks mean two instances can run side by side without duplicate sends (the idempotency key is the
backstop). Journeys are processed sequentially inside a tick, so throughput is bound by
`carepulse.scheduler.batch-size` per `journey-interval-ms`; see
[loadtest-results.md](loadtest-results.md). Retries run inside the journey transaction and hold its row lock
for up to ~3s; acceptable here, but a real provider would warrant moving sends out of the lock.

## Decisions

- **No Kafka:** a stateful, time-delayed per-patient workflow fits "poll Postgres for due rows". Kafka would
  be the next step for multiple consumers or replay.
- **UUID columns instead of JPA relations:** keeps entities flat and queries explicit.
- **Analytics in SQL:** group-bys are clearer and cheaper than entity graphs.
- **Quiet hours defer rather than drop**, and email is exempt.
- **JVM timezone pinned to UTC** at startup (pgjdbc sends it to Postgres; some legacy zone names are rejected).
