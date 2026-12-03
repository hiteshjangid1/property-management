-- Phase 3 (continued): lease lifecycle, deposit disposition, maintenance and notifications.

ALTER TABLE lease ADD COLUMN previous_lease_id UUID REFERENCES lease (id);
ALTER TABLE lease ADD COLUMN sent_for_signature_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE lease ADD COLUMN moved_out_on DATE;
ALTER TABLE lease ADD COLUMN move_out_notes VARCHAR(2000);

CREATE TABLE lease_amendment (
    id                  UUID PRIMARY KEY,
    lease_id            UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    effective_on        DATE NOT NULL,
    kind                VARCHAR(30) NOT NULL,
    rent_amount         NUMERIC(19, 4),
    maintenance_charge  NUMERIC(19, 4),
    end_on              DATE,
    due_day             INT,
    notice_days         INT,
    reason              VARCHAR(500) NOT NULL,
    changes             VARCHAR(4000) NOT NULL,
    approved_by         UUID REFERENCES app_user (id),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE renewal_offer (
    id                  UUID PRIMARY KEY,
    lease_id            UUID NOT NULL REFERENCES lease (id) ON DELETE CASCADE,
    start_on            DATE NOT NULL,
    end_on              DATE NOT NULL,
    rent_amount         NUMERIC(19, 4) NOT NULL,
    maintenance_charge  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    deposit_amount      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    respond_by          DATE NOT NULL,
    status              VARCHAR(20) NOT NULL,
    note                VARCHAR(500),
    responded_at        TIMESTAMP WITH TIME ZONE,
    responded_by        UUID REFERENCES app_user (id),
    successor_lease_id  UUID REFERENCES lease (id),
    created_by          UUID REFERENCES app_user (id),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

ALTER TABLE deposit ADD COLUMN deductions_total NUMERIC(19, 4) NOT NULL DEFAULT 0;
ALTER TABLE deposit ADD COLUMN refund_amount NUMERIC(19, 4);
ALTER TABLE deposit ADD COLUMN disposed_on DATE;
ALTER TABLE deposit ADD COLUMN refund_reference VARCHAR(100);

CREATE TABLE deposit_deduction (
    id           UUID PRIMARY KEY,
    deposit_id   UUID NOT NULL REFERENCES deposit (id) ON DELETE CASCADE,
    category     VARCHAR(30) NOT NULL,
    description  VARCHAR(500) NOT NULL,
    amount       NUMERIC(19, 4) NOT NULL,
    invoice_id   UUID REFERENCES invoice (id),
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE work_order (
    id                    UUID PRIMARY KEY,
    property_id           UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    unit_id               UUID REFERENCES unit (id),
    lease_id              UUID REFERENCES lease (id),
    work_order_no         VARCHAR(40) NOT NULL,
    raised_by_user_id     UUID REFERENCES app_user (id),
    category              VARCHAR(30) NOT NULL,
    title                 VARCHAR(200) NOT NULL,
    description           VARCHAR(4000),
    access_instructions   VARCHAR(1000),
    permission_to_enter   BOOLEAN NOT NULL DEFAULT FALSE,
    priority              VARCHAR(20) NOT NULL,
    status                VARCHAR(20) NOT NULL,
    sla_due_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    assigned_user_id      UUID REFERENCES app_user (id),
    vendor_name           VARCHAR(255),
    scheduled_for         TIMESTAMP WITH TIME ZONE,
    labour_cost           NUMERIC(19, 4),
    materials_cost        NUMERIC(19, 4),
    billable_to           VARCHAR(20),
    escalation_level      INT NOT NULL DEFAULT 0,
    completed_at          TIMESTAMP WITH TIME ZONE,
    closed_at             TIMESTAMP WITH TIME ZONE,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_work_order_no UNIQUE (work_order_no)
);

CREATE TABLE work_order_event (
    id             UUID PRIMARY KEY,
    work_order_id  UUID NOT NULL REFERENCES work_order (id) ON DELETE CASCADE,
    kind           VARCHAR(30) NOT NULL,
    from_status    VARCHAR(20),
    to_status      VARCHAR(20),
    note           VARCHAR(2000),
    actor_user_id  UUID REFERENCES app_user (id),
    occurred_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE notification (
    id                 UUID PRIMARY KEY,
    event              VARCHAR(40) NOT NULL,
    channel            VARCHAR(20) NOT NULL,
    recipient_user_id  UUID REFERENCES app_user (id),
    recipient_address  VARCHAR(255),
    subject            VARCHAR(255) NOT NULL,
    body               VARCHAR(2000) NOT NULL,
    template_id        VARCHAR(100),
    status             VARCHAR(20) NOT NULL,
    error              VARCHAR(500),
    related_type       VARCHAR(30),
    related_id         UUID,
    dedupe_key         VARCHAR(255),
    read_at            TIMESTAMP WITH TIME ZONE,
    sent_at            TIMESTAMP WITH TIME ZONE,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_notification_dedupe UNIQUE (dedupe_key)
);

CREATE TABLE notification_setting (
    event     VARCHAR(40) PRIMARY KEY,
    enabled   BOOLEAN NOT NULL,
    channels  VARCHAR(100) NOT NULL
);

CREATE INDEX ix_amendment_lease ON lease_amendment (lease_id, effective_on);
CREATE INDEX ix_renewal_lease ON renewal_offer (lease_id);
CREATE INDEX ix_deduction_deposit ON deposit_deduction (deposit_id);
CREATE INDEX ix_work_order_property ON work_order (property_id, status);
CREATE INDEX ix_work_order_assignee ON work_order (assigned_user_id);
CREATE INDEX ix_work_order_event ON work_order_event (work_order_id);
CREATE INDEX ix_notification_user ON notification (recipient_user_id, channel);
CREATE INDEX ix_notification_related ON notification (related_type, related_id);
