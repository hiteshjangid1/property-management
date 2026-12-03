-- Phase 3: rent run, invoices, receipts and allocations.

CREATE TABLE number_sequence (
    name        VARCHAR(50) PRIMARY KEY,
    next_value  BIGINT NOT NULL
);

CREATE TABLE invoice (
    id            UUID PRIMARY KEY,
    property_id   UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    lease_id      UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    unit_id       UUID NOT NULL REFERENCES unit (id),
    invoice_no    VARCHAR(40) NOT NULL,
    kind          VARCHAR(20) NOT NULL,
    run_key       VARCHAR(80),
    period_start  DATE,
    period_end    DATE,
    issued_on     DATE NOT NULL,
    due_on        DATE NOT NULL,
    status        VARCHAR(20) NOT NULL,
    total         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    amount_paid   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    void_reason   VARCHAR(500),
    version       BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_invoice_no UNIQUE (invoice_no),
    CONSTRAINT uq_invoice_run_key UNIQUE (run_key)
);

CREATE TABLE invoice_line (
    id             UUID PRIMARY KEY,
    invoice_id     UUID NOT NULL REFERENCES invoice (id) ON DELETE CASCADE,
    charge_type    VARCHAR(30) NOT NULL,
    description    VARCHAR(500) NOT NULL,
    amount         NUMERIC(19, 4) NOT NULL,
    waived_amount  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    waiver_reason  VARCHAR(500),
    waived_by      UUID REFERENCES app_user (id),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE receipt (
    id                 UUID PRIMARY KEY,
    property_id        UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    lease_id           UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    receipt_no         VARCHAR(40) NOT NULL,
    method             VARCHAR(20) NOT NULL,
    status             VARCHAR(20) NOT NULL,
    amount             NUMERIC(19, 4) NOT NULL,
    unapplied_amount   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    received_on        DATE NOT NULL,
    reference          VARCHAR(100),
    gateway_reference  VARCHAR(100),
    idempotency_key    VARCHAR(100),
    proof_document_id  UUID REFERENCES document (id),
    reversal_reason    VARCHAR(500),
    reversed_at        TIMESTAMP WITH TIME ZONE,
    recorded_by        UUID REFERENCES app_user (id),
    version            BIGINT NOT NULL DEFAULT 0,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_receipt_no UNIQUE (receipt_no),
    CONSTRAINT uq_receipt_idempotency UNIQUE (idempotency_key)
);

CREATE TABLE receipt_allocation (
    id          UUID PRIMARY KEY,
    receipt_id  UUID NOT NULL REFERENCES receipt (id) ON DELETE CASCADE,
    invoice_id  UUID NOT NULL REFERENCES invoice (id) ON DELETE CASCADE,
    amount      NUMERIC(19, 4) NOT NULL,
    reversed    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_invoice_property ON invoice (property_id);
CREATE INDEX ix_invoice_lease ON invoice (lease_id);
CREATE INDEX ix_invoice_status ON invoice (status);
CREATE INDEX ix_invoice_line_invoice ON invoice_line (invoice_id);
CREATE INDEX ix_receipt_property ON receipt (property_id);
CREATE INDEX ix_receipt_lease ON receipt (lease_id);
CREATE INDEX ix_allocation_receipt ON receipt_allocation (receipt_id);
CREATE INDEX ix_allocation_invoice ON receipt_allocation (invoice_id);
