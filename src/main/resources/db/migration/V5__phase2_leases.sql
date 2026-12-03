-- Phase 2: people, leases, parties, deposits, notices and consent records.

CREATE TABLE person (
    id                          UUID PRIMARY KEY,
    full_name                   VARCHAR(255) NOT NULL,
    email                       VARCHAR(255),
    phone                       VARCHAR(20),
    id_type                     VARCHAR(30),
    id_number_enc               VARCHAR(255),
    pan_enc                     VARCHAR(255),
    police_verification_status  VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUIRED',
    user_id                     UUID REFERENCES app_user (id),
    created_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_person_user UNIQUE (user_id)
);

CREATE TABLE lease (
    id                    UUID PRIMARY KEY,
    property_id           UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    unit_id               UUID NOT NULL REFERENCES unit (id),
    agreement_type        VARCHAR(30) NOT NULL,
    status                VARCHAR(30) NOT NULL,
    start_on              DATE NOT NULL,
    end_on                DATE NOT NULL,
    lock_in_months        INT NOT NULL DEFAULT 0,
    notice_days           INT NOT NULL DEFAULT 30,
    rent_amount           NUMERIC(19, 4) NOT NULL,
    due_day               INT NOT NULL DEFAULT 5,
    escalation_pct        NUMERIC(5, 2) NOT NULL DEFAULT 0,
    deposit_amount        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    deposit_months        INT NOT NULL DEFAULT 0,
    deposit_refund_days   INT NOT NULL DEFAULT 30,
    stamp_duty            NUMERIC(19, 4) NOT NULL DEFAULT 0,
    estamp_ref            VARCHAR(100),
    registration_no       VARCHAR(100),
    registered_on         DATE,
    tds_applicable        BOOLEAN NOT NULL DEFAULT FALSE,
    tds_rate              NUMERIC(5, 2),
    tds_deductor          VARCHAR(20) NOT NULL DEFAULT 'TENANT',
    maintenance_charge    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    maintenance_included  BOOLEAN NOT NULL DEFAULT FALSE,
    proration_rule        VARCHAR(30) NOT NULL DEFAULT 'ACTUAL_DAYS',
    late_fee_flat         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    late_fee_pct          NUMERIC(5, 2) NOT NULL DEFAULT 0,
    grace_days            INT NOT NULL DEFAULT 3,
    kyc_waiver_reason     VARCHAR(500),
    signed_at             TIMESTAMP WITH TIME ZONE,
    terminated_at         TIMESTAMP WITH TIME ZONE,
    terminated_reason     VARCHAR(500),
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE lease_party (
    id             UUID PRIMARY KEY,
    lease_id       UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    person_id      UUID NOT NULL REFERENCES person (id),
    party_role     VARCHAR(30) NOT NULL,
    portal_access  BOOLEAN NOT NULL DEFAULT FALSE,
    occupies_from  DATE,
    occupies_to    DATE,
    police_verification_document_id UUID REFERENCES document (id),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_lease_party_role UNIQUE (lease_id, person_id, party_role)
);

CREATE TABLE deposit (
    id             UUID PRIMARY KEY,
    lease_id       UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    amount_held    NUMERIC(19, 4) NOT NULL,
    status         VARCHAR(20) NOT NULL,
    received_on    DATE NOT NULL,
    refund_due_on  DATE NOT NULL,
    refunded_on    DATE,
    reference      VARCHAR(100),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_deposit_lease UNIQUE (lease_id)
);

CREATE TABLE notice (
    id                 UUID PRIMARY KEY,
    lease_id           UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    raised_by_party_id UUID REFERENCES lease_party (id),
    kind               VARCHAR(30) NOT NULL,
    effective_on       DATE NOT NULL,
    status             VARCHAR(20) NOT NULL,
    reason             VARCHAR(500),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE consent_record (
    id             UUID PRIMARY KEY,
    user_id        UUID NOT NULL REFERENCES app_user (id),
    purpose        VARCHAR(30) NOT NULL,
    notice_version VARCHAR(50) NOT NULL,
    channel        VARCHAR(30) NOT NULL,
    granted_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    withdrawn_at   TIMESTAMP WITH TIME ZONE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

ALTER TABLE document ADD COLUMN version INT NOT NULL DEFAULT 1;

CREATE INDEX ix_person_email ON person (email);
CREATE INDEX ix_person_pan ON person (pan_enc);
CREATE INDEX ix_lease_property ON lease (property_id);
CREATE INDEX ix_lease_unit ON lease (unit_id);
CREATE INDEX ix_lease_status ON lease (status);
CREATE INDEX ix_lease_party_lease ON lease_party (lease_id);
CREATE INDEX ix_lease_party_person ON lease_party (person_id);
CREATE INDEX ix_notice_lease ON notice (lease_id);
CREATE INDEX ix_consent_user ON consent_record (user_id);
