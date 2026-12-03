-- Phase 1: fee agreements between the company and a property owner.

CREATE TABLE fee_agreement (
    id                  UUID PRIMARY KEY,
    property_id         UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    owner_id            UUID REFERENCES owner (id),
    fee_type            VARCHAR(40) NOT NULL,
    rate                NUMERIC(19, 4) NOT NULL,
    minimum_fee         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    gst_rate            NUMERIC(5, 2) NOT NULL DEFAULT 18,
    approval_threshold  NUMERIC(19, 4) NOT NULL DEFAULT 10000,
    effective_from      DATE NOT NULL,
    effective_to        DATE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_fee_agreement_property ON fee_agreement (property_id);
CREATE INDEX ix_fee_agreement_owner ON fee_agreement (owner_id);
