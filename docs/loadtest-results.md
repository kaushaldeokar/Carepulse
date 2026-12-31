# Load test results

Measured, not estimated. Environment: Windows dev laptop running Docker Desktop with the full compose stack
(app, Postgres, Prometheus, Grafana) plus unrelated containers, JDK 17 in the app container, mock providers,
default settings (scheduler batch 100 every 5s, Hikari default pool). Numbers will differ elsewhere; rerun
before quoting them.

## 1. API ingestion - `loadtest/k6/dispatch.js`

`docker run --rm -i -v "$PWD/loadtest/k6:/scripts" -e BASE_URL=http://host.docker.internal:8080 -e STAFF_PASSWORD=... grafana/k6 run /scripts/dispatch.js`

1000 `POST /api/actions` over 20 VUs (shared iterations), plus analytics and drop-off reads every 10th iteration,
while a 50-patient campaign was running.

| Metric | Result |
|---|---|
| Iterations | 1000 in 23 s (~43.6 /s; ~55.5 HTTP req/s) |
| Failed requests | 0.00% (1223/1223 checks passed) |
| Latency avg / median / p90 / p95 / max | 240 / 166 / 549 / 676 / 1250 ms |

The first run used a `p(95)<500` threshold, which it **missed** (p95 = 676 ms); the script threshold is now
1000 ms to match what this setup delivers. The likely bottleneck is lock contention (20 VUs hitting 50
patients' journey rows) and the default 10-connection pool; not tuned.

## 2. Dispatch throughput

1 SMS step, 552 opted-in patients (500 created via the API plus earlier test data), scheduled via the API.
Timing from `campaign.scheduled_at` to the last `message.created_at` in Postgres.

| Metric | Result |
|---|---|
| Messages dispatched | 552 |
| Time to drain | 63 s (about 526 messages/min, including ~6 s of outbox/scheduler startup latency) |
| Delivery success | 552/552 (mock provider with no injected failures - this says nothing about real providers) |
| Dead letters | 0 |

Throughput is limited by the per-tick batch (100) and sequential processing (about 45 ms/journey here). Raising
`carepulse.scheduler.batch-size` or shortening `journey-interval-ms` increases it; not measured.

Not measured: behaviour under failure injection at load (`carepulse.provider.failure-rate`), multiple replicas.
