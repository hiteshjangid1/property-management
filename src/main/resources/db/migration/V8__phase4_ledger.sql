-- Phase 4: double-entry ledger, accounting periods, bank reconciliation,
-- management-fee invoices, TDS capture and export jobs.

CREATE TABLE ledger_account (
    id              UUID PRIMARY KEY,
    code            VARCHAR(20) NOT NULL,
    name            VARCHAR(120) NOT NULL,
    type            VARCHAR(20) NOT NULL,
    system_account  BOOLEAN NOT NULL DEFAULT FALSE,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_ledger_account_code UNIQUE (code)
);

CREATE TABLE journal_entry (
    id           UUID PRIMARY KEY,
    entry_no     VARCHAR(40) NOT NULL,
    entry_date   DATE NOT NULL,
    memo         VARCHAR(500),
    source_type  VARCHAR(40) NOT NULL,
    source_id    UUID,
    property_id  UUID REFERENCES property (id),
    status       VARCHAR(20) NOT NULL,
    posted_by    UUID REFERENCES app_user (id),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_journal_entry_no UNIQUE (entry_no)
);

CREATE TABLE journal_line (
    id           UUID PRIMARY KEY,
    entry_id     UUID NOT NULL REFERENCES journal_entry (id) ON DELETE CASCADE,
    account_id   UUID NOT NULL REFERENCES ledger_account (id),
    debit        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    credit       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    description  VARCHAR(500),
    property_id  UUID REFERENCES property (id),
    lease_id     UUID REFERENCES lease (id),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE ledger_posting (
    id           UUID PRIMARY KEY,
    posting_key  VARCHAR(150) NOT NULL,
    entry_id     UUID REFERENCES journal_entry (id),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_ledger_posting_key UNIQUE (posting_key)
);

CREATE TABLE accounting_period (
    id          UUID PRIMARY KEY,
    label       VARCHAR(60) NOT NULL,
    start_on    DATE NOT NULL,
    end_on      DATE NOT NULL,
    status      VARCHAR(20) NOT NULL,
    closed_by   UUID REFERENCES app_user (id),
    closed_at   TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_accounting_period_label UNIQUE (label)
);

CREATE TABLE bank_transaction (
    id              UUID PRIMARY KEY,
    property_id     UUID REFERENCES property (id),
    account_code    VARCHAR(20) NOT NULL,
    value_date      DATE NOT NULL,
    description     VARCHAR(500) NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL,
    reference       VARCHAR(100),
    status          VARCHAR(20) NOT NULL,
    matched_line_id UUID REFERENCES journal_line (id),
    matched_at      TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE management_fee_invoice (
    id                UUID PRIMARY KEY,
    property_id       UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    owner_id          UUID REFERENCES owner (id),
    invoice_no        VARCHAR(40) NOT NULL,
    period_label      VARCHAR(7) NOT NULL,
    base_fee          NUMERIC(19, 4) NOT NULL,
    gst_rate          NUMERIC(5, 2) NOT NULL,
    gst_amount        NUMERIC(19, 4) NOT NULL,
    total             NUMERIC(19, 4) NOT NULL,
    tds_amount        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    paid_amount       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    status            VARCHAR(20) NOT NULL,
    issued_on         DATE NOT NULL,
    due_on            DATE NOT NULL,
    paid_on           DATE,
    reference         VARCHAR(100),
    journal_entry_id  UUID REFERENCES journal_entry (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_management_fee_no UNIQUE (invoice_no)
);

CREATE TABLE export_job (
    id            UUID PRIMARY KEY,
    job_type      VARCHAR(40) NOT NULL,
    file_format   VARCHAR(10) NOT NULL,
    status        VARCHAR(20) NOT NULL,
    property_id   UUID REFERENCES property (id),
    requested_by  UUID REFERENCES app_user (id),
    file_name     VARCHAR(255),
    row_count     INTEGER,
    error         VARCHAR(1000),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    started_at    TIMESTAMP WITH TIME ZONE,
    finished_at   TIMESTAMP WITH TIME ZONE
);

CREATE INDEX ix_journal_entry_date ON journal_entry (entry_date);
CREATE INDEX ix_journal_entry_property ON journal_entry (property_id);
CREATE INDEX ix_journal_line_entry ON journal_line (entry_id);
CREATE INDEX ix_journal_line_account ON journal_line (account_id);
CREATE INDEX ix_journal_line_lease ON journal_line (lease_id);
CREATE INDEX ix_bank_transaction_status ON bank_transaction (status);
CREATE INDEX ix_management_fee_property ON management_fee_invoice (property_id);
CREATE INDEX ix_export_job_requested ON export_job (requested_by);
