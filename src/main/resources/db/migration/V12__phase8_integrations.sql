-- Phase 8: post-launch integrations. Gateway webhook reconciliation, e-sign/e-stamp,
-- tenant screening, and owner distributions for multi-investor entities.

CREATE TABLE gateway_webhook_event (
    id                 UUID PRIMARY KEY,
    provider           VARCHAR(30) NOT NULL,
    event_type         VARCHAR(60) NOT NULL,
    gateway_reference  VARCHAR(120),
    signature          VARCHAR(255),
    payload            VARCHAR(8000),
    status             VARCHAR(20) NOT NULL,
    note               VARCHAR(1000),
    received_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    reconciled_at      TIMESTAMP WITH TIME ZONE
);

CREATE TABLE esign_request (
    id             UUID PRIMARY KEY,
    lease_id       UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    document_id    UUID REFERENCES document (id),
    provider       VARCHAR(30) NOT NULL,
    envelope_id    VARCHAR(120),
    status         VARCHAR(20) NOT NULL,
    signers        VARCHAR(2000),
    requested_by   UUID REFERENCES app_user (id),
    requested_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at   TIMESTAMP WITH TIME ZONE
);

CREATE TABLE estamp_certificate (
    id              UUID PRIMARY KEY,
    lease_id        UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    provider        VARCHAR(30) NOT NULL,
    certificate_no  VARCHAR(120),
    stamp_duty      NUMERIC(19, 4) NOT NULL,
    state           VARCHAR(60),
    article         VARCHAR(120),
    status          VARCHAR(20) NOT NULL,
    issued_at       TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE screening_report (
    id                 UUID PRIMARY KEY,
    lease_id           UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    person_id          UUID REFERENCES person (id),
    provider           VARCHAR(30) NOT NULL,
    status             VARCHAR(20) NOT NULL,
    score              INT,
    recommendation     VARCHAR(30),
    summary            VARCHAR(4000),
    consent_record_id  UUID REFERENCES consent_record (id),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE owner_investor (
    id          UUID PRIMARY KEY,
    owner_id    UUID NOT NULL REFERENCES owner (id) ON DELETE CASCADE,
    name        VARCHAR(255) NOT NULL,
    email       VARCHAR(255),
    pan         VARCHAR(10),
    share_pct   NUMERIC(9, 4) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE owner_distribution (
    id           UUID PRIMARY KEY,
    owner_id     UUID NOT NULL REFERENCES owner (id) ON DELETE CASCADE,
    property_id  UUID NOT NULL REFERENCES property (id),
    payout_id    UUID REFERENCES owner_payout (id),
    investor_id  UUID NOT NULL REFERENCES owner_investor (id),
    amount       NUMERIC(19, 4) NOT NULL,
    status       VARCHAR(20) NOT NULL,
    paid_on      DATE,
    reference    VARCHAR(100),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_gateway_webhook_status ON gateway_webhook_event (provider, status);
CREATE INDEX ix_gateway_webhook_reference ON gateway_webhook_event (gateway_reference);
CREATE INDEX ix_esign_lease ON esign_request (lease_id);
CREATE INDEX ix_estamp_lease ON estamp_certificate (lease_id);
CREATE INDEX ix_screening_lease ON screening_report (lease_id);
CREATE INDEX ix_owner_investor_owner ON owner_investor (owner_id);
CREATE INDEX ix_owner_distribution_owner ON owner_distribution (owner_id, status);
CREATE INDEX ix_owner_distribution_payout ON owner_distribution (payout_id);
