CREATE TABLE patient (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_ref   TEXT NOT NULL UNIQUE,
    first_name_enc BYTEA,
    last_name_enc  BYTEA,
    email_enc      BYTEA,
    phone_enc      BYTEA,
    timezone      TEXT NOT NULL DEFAULT 'UTC',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE patient_consent (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  UUID NOT NULL REFERENCES patient (id),
    channel     TEXT NOT NULL,
    status      TEXT NOT NULL,            -- OPT_IN | OPT_OUT
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (patient_id, channel)
);

CREATE TABLE campaign (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          TEXT NOT NULL,
    type          TEXT NOT NULL,
    status        TEXT NOT NULL,          -- DRAFT | SCHEDULED | RUNNING | COMPLETED
    created_by    TEXT NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    scheduled_at  TIMESTAMPTZ
);

CREATE TABLE journey_step (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    campaign_id   UUID NOT NULL REFERENCES campaign (id),
    step_order    INT NOT NULL,
    channel       TEXT NOT NULL,
    template_id   TEXT NOT NULL,
    wait_seconds  INT NOT NULL DEFAULT 0, -- delay applied BEFORE this step
    UNIQUE (campaign_id, step_order)
);

CREATE TABLE journey_instance (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    campaign_id     UUID NOT NULL REFERENCES campaign (id),
    patient_id      UUID NOT NULL REFERENCES patient (id),
    current_step    INT NOT NULL DEFAULT 0,
    state           TEXT NOT NULL,        -- ACTIVE | WAITING | COMPLETED | SUPPRESSED
    next_action_at  TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (campaign_id, patient_id)
);

CREATE TABLE message (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    journey_instance_id  UUID NOT NULL REFERENCES journey_instance (id),
    step_id              UUID NOT NULL REFERENCES journey_step (id),
    channel              TEXT NOT NULL,
    idempotency_key      TEXT NOT NULL UNIQUE,
    status               TEXT NOT NULL,   -- REQUESTED | SENT | DELIVERED | READ | ACTED | FAILED | DEAD_LETTERED
    attempt              INT NOT NULL DEFAULT 1,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE delivery_event (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id   UUID NOT NULL REFERENCES message (id),
    event_type   TEXT NOT NULL,           -- SENT | DELIVERED | READ | CLICKED | FAILED
    occurred_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE patient_action (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id    UUID NOT NULL REFERENCES patient (id),
    action_type   TEXT NOT NULL,         -- APPOINTMENT_CONFIRMED | PAYMENT_POSTED
    reference_id  TEXT,
    occurred_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE suppression_list (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  UUID NOT NULL REFERENCES patient (id),
    reason      TEXT,
    expires_at  TIMESTAMPTZ               -- NULL = suppressed indefinitely
);

CREATE TABLE audit_log (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor        TEXT NOT NULL,
    action       TEXT NOT NULL,
    entity_type  TEXT NOT NULL,
    entity_id    TEXT,
    occurred_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE outbox_event (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_type    TEXT NOT NULL,
    aggregate_id  TEXT NOT NULL,
    payload_json  JSONB NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at  TIMESTAMPTZ             -- NULL until processed
);

CREATE TABLE dead_letter (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id    UUID NOT NULL REFERENCES message (id),
    reason        TEXT,
    payload_json  JSONB,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    replayed_at   TIMESTAMPTZ
);

CREATE INDEX idx_journey_due ON journey_instance (state, next_action_at);
CREATE INDEX idx_journey_patient ON journey_instance (patient_id);
CREATE INDEX idx_message_journey ON message (journey_instance_id, status);
CREATE INDEX idx_action_patient ON patient_action (patient_id, occurred_at);
CREATE INDEX idx_outbox_unpublished ON outbox_event (created_at) WHERE published_at IS NULL;
CREATE INDEX idx_dead_letter_open ON dead_letter (created_at) WHERE replayed_at IS NULL;
