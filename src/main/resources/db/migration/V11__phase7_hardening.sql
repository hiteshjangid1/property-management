-- Phase 7: hardening and go-live. Grievance redressal (DPDP) and reconciled opening-balance
-- imports for the data-migration dry run.

CREATE TABLE grievance (
    id                    UUID PRIMARY KEY,
    reference             VARCHAR(30) NOT NULL,
    property_id           UUID REFERENCES property (id) ON DELETE CASCADE,
    raised_by_user_id     UUID NOT NULL REFERENCES app_user (id),
    category              VARCHAR(30) NOT NULL,
    subject               VARCHAR(200) NOT NULL,
    description           VARCHAR(4000) NOT NULL,
    status                VARCHAR(20) NOT NULL,
    assigned_to_user_id   UUID REFERENCES app_user (id),
    resolution_note       VARCHAR(4000),
    due_on                DATE,
    resolved_at           TIMESTAMP WITH TIME ZONE,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_grievance_reference UNIQUE (reference)
);

CREATE TABLE opening_balance_import (
    id                 UUID PRIMARY KEY,
    property_id        UUID REFERENCES property (id),
    as_on              DATE NOT NULL,
    status             VARCHAR(20) NOT NULL,
    row_count          INT NOT NULL,
    total_debit        NUMERIC(19, 4) NOT NULL,
    total_credit       NUMERIC(19, 4) NOT NULL,
    journal_entry_id   UUID REFERENCES journal_entry (id),
    created_by         UUID REFERENCES app_user (id),
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_grievance_property ON grievance (property_id, status);
CREATE INDEX ix_grievance_user ON grievance (raised_by_user_id);
CREATE INDEX ix_grievance_status ON grievance (status, due_on);
CREATE INDEX ix_opening_balance_property ON opening_balance_import (property_id);
