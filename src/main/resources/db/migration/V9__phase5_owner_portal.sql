-- Phase 5: owner portal, owner statements, payouts and expense approvals.

ALTER TABLE owner ADD COLUMN user_id UUID REFERENCES app_user (id);
ALTER TABLE owner ADD CONSTRAINT uq_owner_user UNIQUE (user_id);

CREATE TABLE owner_statement (
    id               UUID PRIMARY KEY,
    owner_id         UUID NOT NULL REFERENCES owner (id),
    property_id      UUID NOT NULL REFERENCES property (id),
    period_start     DATE NOT NULL,
    period_end       DATE NOT NULL,
    fy_label         VARCHAR(7) NOT NULL,
    gross_income     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    expenses         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    management_fee   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    gst_on_fee       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tds_credit       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    net_to_owner     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    status           VARCHAR(20) NOT NULL,
    generated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at     TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_owner_statement_period UNIQUE (owner_id, property_id, period_start, period_end)
);

CREATE TABLE statement_line (
    id            UUID PRIMARY KEY,
    statement_id  UUID NOT NULL REFERENCES owner_statement (id) ON DELETE CASCADE,
    line_type     VARCHAR(30) NOT NULL,
    category      VARCHAR(120),
    description   VARCHAR(500),
    amount        NUMERIC(19, 4) NOT NULL,
    source_type   VARCHAR(40),
    source_id     UUID,
    entry_id      UUID REFERENCES journal_entry (id),
    line_date     DATE NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE owner_payout (
    id                UUID PRIMARY KEY,
    owner_id          UUID NOT NULL REFERENCES owner (id),
    property_id       UUID NOT NULL REFERENCES property (id),
    statement_id      UUID REFERENCES owner_statement (id),
    payout_no         VARCHAR(40) NOT NULL,
    amount            NUMERIC(19, 4) NOT NULL,
    method            VARCHAR(20) NOT NULL,
    reference         VARCHAR(100),
    status            VARCHAR(20) NOT NULL,
    scheduled_for     DATE,
    paid_on           DATE,
    journal_entry_id  UUID REFERENCES journal_entry (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_owner_payout_no UNIQUE (payout_no)
);

CREATE TABLE expense_approval (
    id                UUID PRIMARY KEY,
    property_id       UUID NOT NULL REFERENCES property (id),
    owner_id          UUID REFERENCES owner (id),
    work_order_id     UUID NOT NULL REFERENCES work_order (id),
    amount            NUMERIC(19, 4) NOT NULL,
    status            VARCHAR(20) NOT NULL,
    requested_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_at        TIMESTAMP WITH TIME ZONE,
    decided_by        UUID REFERENCES app_user (id),
    note              VARCHAR(1000),
    journal_entry_id  UUID REFERENCES journal_entry (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_expense_approval_work_order UNIQUE (work_order_id)
);

CREATE INDEX ix_owner_statement_owner ON owner_statement (owner_id);
CREATE INDEX ix_owner_statement_property ON owner_statement (property_id);
CREATE INDEX ix_owner_statement_fy ON owner_statement (fy_label);
CREATE INDEX ix_statement_line_statement ON statement_line (statement_id);
CREATE INDEX ix_owner_payout_owner ON owner_payout (owner_id);
CREATE INDEX ix_owner_payout_property ON owner_payout (property_id);
CREATE INDEX ix_expense_approval_property ON expense_approval (property_id);
CREATE INDEX ix_expense_approval_status ON expense_approval (status);
