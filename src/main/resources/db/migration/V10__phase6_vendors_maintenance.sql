-- Phase 6: vendor portal, quotes, invoices/payables, work-order photos, assets and
-- preventive-maintenance schedules.

CREATE TABLE vendor (
    id                UUID PRIMARY KEY,
    property_id       UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    legal_name        VARCHAR(255) NOT NULL,
    contact_name      VARCHAR(255),
    phone             VARCHAR(20),
    email             VARCHAR(255),
    category          VARCHAR(30) NOT NULL,
    pan               VARCHAR(10),
    gstin             VARCHAR(15),
    kyc_status        VARCHAR(20) NOT NULL,
    insurance_expiry  DATE,
    status            VARCHAR(20) NOT NULL,
    rating            INT,
    notes             VARCHAR(2000),
    user_id           UUID REFERENCES app_user (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_vendor_property_email UNIQUE (property_id, email),
    CONSTRAINT uq_vendor_user UNIQUE (user_id)
);

ALTER TABLE work_order ADD COLUMN vendor_id UUID REFERENCES vendor (id);

CREATE TABLE work_order_attachment (
    id             UUID PRIMARY KEY,
    work_order_id  UUID NOT NULL REFERENCES work_order (id) ON DELETE CASCADE,
    document_id    UUID NOT NULL REFERENCES document (id) ON DELETE CASCADE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_work_order_attachment UNIQUE (work_order_id, document_id)
);

CREATE TABLE vendor_quote (
    id             UUID PRIMARY KEY,
    work_order_id  UUID NOT NULL REFERENCES work_order (id) ON DELETE CASCADE,
    vendor_id      UUID NOT NULL REFERENCES vendor (id),
    amount         NUMERIC(19, 4) NOT NULL,
    scope          VARCHAR(2000),
    status         VARCHAR(20) NOT NULL,
    note           VARCHAR(1000),
    submitted_at   TIMESTAMP WITH TIME ZONE,
    decided_at     TIMESTAMP WITH TIME ZONE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE vendor_invoice (
    id                UUID PRIMARY KEY,
    vendor_id         UUID NOT NULL REFERENCES vendor (id),
    property_id       UUID NOT NULL REFERENCES property (id),
    work_order_id     UUID REFERENCES work_order (id),
    invoice_no        VARCHAR(60) NOT NULL,
    amount            NUMERIC(19, 4) NOT NULL,
    gst_amount        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tds_amount        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    status            VARCHAR(20) NOT NULL,
    invoice_date      DATE NOT NULL,
    due_on            DATE,
    paid_on           DATE,
    journal_entry_id  UUID REFERENCES journal_entry (id),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_vendor_invoice_no UNIQUE (vendor_id, invoice_no)
);

CREATE TABLE asset (
    id              UUID PRIMARY KEY,
    property_id     UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    unit_id         UUID REFERENCES unit (id),
    name            VARCHAR(200) NOT NULL,
    category        VARCHAR(40) NOT NULL,
    installed_on    DATE,
    warranty_until  DATE,
    notes           VARCHAR(2000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE maintenance_schedule (
    id                 UUID PRIMARY KEY,
    property_id        UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    unit_id            UUID REFERENCES unit (id),
    asset_id           UUID REFERENCES asset (id) ON DELETE SET NULL,
    title              VARCHAR(200) NOT NULL,
    category           VARCHAR(30) NOT NULL,
    cadence_days       INT NOT NULL,
    next_due_on        DATE NOT NULL,
    last_completed_on  DATE,
    last_generated_on  DATE,
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_vendor_property ON vendor (property_id, status);
CREATE INDEX ix_vendor_user ON vendor (user_id);
CREATE INDEX ix_work_order_vendor ON work_order (vendor_id);
CREATE INDEX ix_work_order_attachment_work_order ON work_order_attachment (work_order_id);
CREATE INDEX ix_vendor_quote_work_order ON vendor_quote (work_order_id);
CREATE INDEX ix_vendor_quote_vendor ON vendor_quote (vendor_id);
CREATE INDEX ix_vendor_invoice_vendor ON vendor_invoice (vendor_id, status);
CREATE INDEX ix_vendor_invoice_property ON vendor_invoice (property_id, status);
CREATE INDEX ix_asset_property ON asset (property_id);
CREATE INDEX ix_maintenance_schedule_due ON maintenance_schedule (active, next_due_on);
CREATE INDEX ix_maintenance_schedule_property ON maintenance_schedule (property_id);
