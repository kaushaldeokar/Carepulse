# 5-minute demo

Setup: `cp .env.example .env && docker compose up --build` (use `APP_PORT=8088` if 8080 is busy). Examples use
bash + `jq`; set `B=http://localhost:8080`.

```bash
TOKEN=$(curl -s $B/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"staff","password":"<CAREPULSE_STAFF_PASSWORD>"}' | jq -r .token)
H="Authorization: Bearer $TOKEN"; J='Content-Type: application/json'
```

| Time | Do | Say |
|---|---|---|
| 0:00 | - | Patients get redundant messages, staff chase manually, nobody can see what worked. |
| 0:30 | `docker compose ps`; `curl $B/actuator/health` | One app + Postgres; Prometheus/Grafana optional. |
| 1:00 | create two patients (below) | PII is encrypted; consent is per channel. |
| 1:30 | create + schedule the campaign | Campaign and outbox row commit together. |
| 2:00 | `curl -H "$H" $B/api/journeys/demo-1` repeatedly | SMS now, email after 10s, push 10s later. |
| 3:00 | record an action **right after the SMS** | Journey is suppressed; no more messages. |
| 3:30 | analytics + drop-offs | demo-1 converted; demo-2 (3 touches, no action) needs a call. |
| 4:15 | Grafana http://localhost:3000 (admin/admin) | Sent/failed, journey states, dead letters, scheduler latency. |
| 4:40 | failure demo (below) | Retries, dead letter, replay. |

```bash
curl -s $B/api/patients -H "$H" -H "$J" -d '{"patientRef":"demo-1","firstName":"Ada","lastName":"Lovelace","email":"ada@example.com","phone":"+15550001111","consents":{"SMS":"OPT_IN","EMAIL":"OPT_IN","PUSH":"OPT_IN"}}'
curl -s $B/api/patients -H "$H" -H "$J" -d '{"patientRef":"demo-2","firstName":"Bob","lastName":"Ross","email":"bob@example.com","phone":"+15550002222","consents":{"SMS":"OPT_IN","EMAIL":"OPT_IN","PUSH":"OPT_IN"}}'

CID=$(curl -s $B/api/campaigns -H "$H" -H "$J" -d '{"name":"Appt reminder","type":"APPOINTMENT","steps":[
 {"channel":"SMS","templateId":"appointment_reminder_sms","waitSeconds":0},
 {"channel":"EMAIL","templateId":"appointment_reminder_email","waitSeconds":10},
 {"channel":"PUSH","templateId":"appointment_reminder_push","waitSeconds":10}]}' | jq -r .id)
curl -s -X POST $B/api/campaigns/$CID/schedule -H "$H"

# once the SMS shows up for demo-1 (~5s):
curl -s $B/api/actions -H "$H" -H "$J" -d '{"patientRef":"demo-1","actionType":"APPOINTMENT_CONFIRMED","referenceId":"appt-1"}'
curl -s $B/api/analytics/campaigns/$CID -H "$H"
curl -s $B/api/analytics/drop-offs -H "$H"
```

Failure demo: the mock provider rejects any destination containing `fail`.

```bash
curl -s $B/api/patients -H "$H" -H "$J" -d '{"patientRef":"flaky","firstName":"Fay","email":"fail@example.com","consents":{"EMAIL":"OPT_IN"}}'
# campaign with one EMAIL step (payment_due_email), schedule it, then:
docker compose exec postgres psql -U carepulse -d carepulse -c "select id, reason from dead_letter where replayed_at is null"
curl -s -X POST $B/api/dlq/<id>/replay -H "$H"     # fails again -> new dead letter (address still bad)
```

Suppression-list and quiet-hours demos: `insert into suppression_list (patient_id, reason) select id, 'demo' from
patient where patient_ref = 'demo-2'`; or create a patient with `"timezone"` where it is currently 21:00-08:00 and
start the app with `QUIET_HOURS_ENABLED=true` (the SMS is deferred until 08:00 local).

Note: a campaign targets every opted-in patient in the database, so re-running after other data exists will
include those patients.
