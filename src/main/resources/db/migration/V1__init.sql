-- Needed so the exclusion constraint can mix "=" on provider_id with "&&" on a time range.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE app_user (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'CUSTOMER')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE provider (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    title       VARCHAR(120),
    -- Daily working window, in the business time zone.
    work_start  TIME NOT NULL DEFAULT '09:00',
    work_end    TIME NOT NULL DEFAULT '17:00',
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (work_end > work_start)
);

CREATE TABLE service (
    id               BIGSERIAL PRIMARY KEY,
    name             VARCHAR(120) NOT NULL UNIQUE,
    duration_minutes INT NOT NULL CHECK (duration_minutes BETWEEN 5 AND 480),
    price_cents      INT NOT NULL CHECK (price_cents >= 0),
    active           BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE appointment (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES app_user (id),
    provider_id  BIGINT NOT NULL REFERENCES provider (id),
    service_id   BIGINT NOT NULL REFERENCES service (id),
    starts_at    TIMESTAMPTZ NOT NULL,
    ends_at      TIMESTAMPTZ NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED', 'CANCELLED')),
    notes        VARCHAR(500),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    version      BIGINT NOT NULL DEFAULT 0,
    CHECK (ends_at > starts_at),
    -- The database itself guarantees a provider can never be double-booked,
    -- even when two requests race each other.
    CONSTRAINT no_double_booking EXCLUDE USING gist (
        provider_id WITH =,
        tstzrange(starts_at, ends_at, '[)') WITH &&
    ) WHERE (status = 'BOOKED')
);

-- "My appointments" and admin listing by provider/day both hit these.
CREATE INDEX idx_appointment_customer ON appointment (customer_id, starts_at DESC);
CREATE INDEX idx_appointment_provider_start ON appointment (provider_id, starts_at) WHERE status = 'BOOKED';
