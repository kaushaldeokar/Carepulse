# Threat model (lightweight)

Not a compliance assessment. CarePulse is **not HIPAA compliant**; this lists what it does and what it doesn't.

## Assets

Patient contact details and names (PII), consent state, the message history (which implies care activity),
staff credentials/JWTs, and the encryption key.

## Mitigations

| Threat | Mitigation |
|---|---|
| Database dump exposes PII | name/email/phone stored as AES-256-GCM ciphertext (random IV per value); decrypted only inside a channel adapter at send time |
| PII in logs | custom Logback converter masks emails/phones; the mock provider logs only message length; `Contact.toString` omits data |
| PII in events/APIs | outbox payloads hold ids only; patient endpoints never return contact details |
| Unauthenticated access | JWT (HMAC-SHA256) required for every `/api` route; short TTL (60 min); secret must be >= 32 bytes or startup fails |
| Credential guessing / timing | constant-time credential comparison |
| Untracked staff changes | `audit_log` row in the same transaction as every mutation (`MANDATORY` propagation) |
| Messaging opted-out patients | explicit OPT_IN required per channel; suppression list; quiet hours |
| Duplicate / racing sends | idempotency key + row locks |
| Template path traversal | template ids must match `[A-Za-z0-9_-]+` |
| Container privileges | app container runs as a non-root user |

## Known gaps

- One shared staff account; no roles, no per-user audit identity beyond that name.
- No JWT revocation or refresh; no login rate limiting.
- `/actuator/prometheus` is unauthenticated so Prometheus can scrape it; restrict it at the network layer.
- Encryption key comes from an env var (SHA-256 derived), with no rotation or KMS. Ciphertext is not versioned.
- `patient_ref` and timestamps are plaintext; `patient_ref` must not be an identifier like an SSN or MRN.
- No TLS termination in this repo; put a proxy in front.
- No retention/deletion policy for audit, message or action data.
