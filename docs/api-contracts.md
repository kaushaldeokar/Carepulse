# API contracts

All endpoints except `POST /api/auth/login` and `/actuator/health|info|prometheus` require
`Authorization: Bearer <jwt>`. Errors are `{"error": "message"}` with 400 (validation / unknown template /
bad timezone), 401, 404 or 409.

## Auth

`POST /api/auth/login` `{"username","password"}` -> `{"token","expiresInMinutes"}` (401 on bad credentials).

## Patients and preferences

`POST /api/patients` -> 201 (409 if `patientRef` exists)
```json
{"patientRef":"p-1","firstName":"Ada","lastName":"Lovelace","email":"ada@example.com",
 "phone":"+15550001111","timezone":"Asia/Kolkata","consents":{"SMS":"OPT_IN","EMAIL":"OPT_IN"}}
```
Response never echoes PII: `{"patientRef","timezone","consents":{...}}`.

`GET /api/preferences/{patientRef}` -> same shape.
`PUT /api/preferences/{patientRef}` `{"consents":{"SMS":"OPT_OUT"}}` -> updated summary.
Channels: `SMS EMAIL PUSH VOICE`. Status: `OPT_IN OPT_OUT`. A channel without an explicit `OPT_IN` is never used.

## Campaigns

`POST /api/campaigns` -> 201
```json
{"name":"Appt reminder","type":"APPOINTMENT","steps":[
  {"channel":"SMS","templateId":"appointment_reminder_sms","waitSeconds":0},
  {"channel":"EMAIL","templateId":"appointment_reminder_email","waitSeconds":10}]}
```
`waitSeconds` is the delay before that step. Template ids are files in `src/main/resources/templates`:
`appointment_reminder_{sms,email,push,voice}`, `payment_due_{sms,email}`. Variables: `{{firstName}}`, `{{lastName}}`.

`GET /api/campaigns/{id}` -> campaign + steps (`DRAFT|SCHEDULED|RUNNING|COMPLETED`).
`POST /api/campaigns/{id}/schedule` -> 200; 409 unless the campaign is `DRAFT`.

## Actions

`POST /api/actions` `{"patientRef","actionType":"APPOINTMENT_CONFIRMED|PAYMENT_POSTED","referenceId"}` -> 201
`{"actionId","suppressedJourneys"}`. 404 for an unknown patient.

## Journeys

`GET /api/journeys/{patientRef}` -> journeys with `state`, `currentStep`, `nextActionAt` and their messages
(`channel`, `status`, `attempt`).

## Analytics

`GET /api/analytics/campaigns/{id}` ->
```json
{"campaignId":"...","name":"...","status":"COMPLETED","journeysByState":{"COMPLETED":2},
 "messagesByStatus":{"ACTED":1,"DELIVERED":5},"totalJourneys":2,"convertedJourneys":1,"conversionRate":0.5}
```
Converted = journeys with a message attributed to a patient action.

`GET /api/analytics/drop-offs?minTouches=2` -> `[{"patientRef","campaignId","touches","firstTouchAt","lastTouchAt"}]`:
journeys with at least `minTouches` delivered messages and no patient action since the first one.

## Dead letters

`POST /api/dlq/{id}/replay` -> `{"deadLetterId","newMessageId","attempt","status"}`; 409 if already replayed.
Dead letters are visible in Postgres (`select * from dead_letter where replayed_at is null`) and via the
`carepulse_dead_letter_depth` metric.

## UI list endpoints and suppression

- `GET /api/patients` (latest 200), `GET /api/campaigns` (latest 50), `GET /api/dlq` (latest 50),
  `GET /api/audit` (latest 50).
- `GET /api/journeys?campaignId=` - latest 200 journeys across patients, with `patientRef`, `currentStep`,
  `totalSteps` and messages.
- `POST /api/suppressions` `{"patientRef","reason","hours"}` (omit `hours` for indefinite) -> 201;
  `DELETE /api/suppressions/{patientRef}` -> `{"removed": n}`. Takes effect at the patient's next send.

## Operations

`/actuator/health`, `/actuator/prometheus`. Metrics: `carepulse_messages_sent_total{channel,status}`,
`carepulse_journeys_completed_total`, `carepulse_journeys_suppressed_total`, `carepulse_dead_letter_depth`,
`carepulse_journey_state{state}`, `carepulse_scheduler_run_seconds_*`.
