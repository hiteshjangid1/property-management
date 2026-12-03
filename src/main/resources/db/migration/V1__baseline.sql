-- Phase 0 baseline: company, users, roles, property scope, invitations, audit.
-- Portable between PostgreSQL 16 and H2 (PostgreSQL mode).

CREATE TABLE company (
    id              UUID PRIMARY KEY,
    legal_name      VARCHAR(255) NOT NULL,
    gstin           VARCHAR(20),
    pan_enc         VARCHAR(255),
    address         VARCHAR(500),
    state           VARCHAR(100),
    phone           VARCHAR(20),
    email           VARCHAR(255),
    logo_key        VARCHAR(255),
    fy_start_month  INT NOT NULL DEFAULT 4,
    timezone        VARCHAR(60) NOT NULL DEFAULT 'Asia/Kolkata',
    currency        VARCHAR(3) NOT NULL DEFAULT 'INR',
    bank_accounts   VARCHAR(4000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE app_role (
    id          UUID PRIMARY KEY,
    code        VARCHAR(50) NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL,
    is_system   BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE role_permission (
    role_id     UUID NOT NULL REFERENCES app_role (id) ON DELETE CASCADE,
    permission  VARCHAR(100) NOT NULL,
    PRIMARY KEY (role_id, permission)
);

CREATE TABLE app_user (
    id              UUID PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    phone           VARCHAR(20),
    full_name       VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(100),
    status          VARCHAR(20) NOT NULL,
    mfa_enabled     BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_secret      VARCHAR(255),
    last_login_at   TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE user_role (
    user_id  UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    role_id  UUID NOT NULL REFERENCES app_role (id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE user_property (
    user_id      UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    property_id  UUID NOT NULL,
    PRIMARY KEY (user_id, property_id)
);

CREATE TABLE property (
    id                      UUID PRIMARY KEY,
    name                    VARCHAR(255) NOT NULL,
    address_line1           VARCHAR(500) NOT NULL,
    locality                VARCHAR(255),
    city                    VARCHAR(100) NOT NULL,
    state                   VARCHAR(100) NOT NULL,
    pin_code                VARCHAR(10) NOT NULL,
    property_type           VARCHAR(30) NOT NULL,
    status                  VARCHAR(20) NOT NULL,
    default_deposit_months  INT NOT NULL DEFAULT 2,
    default_due_day         INT NOT NULL DEFAULT 5,
    grace_days              INT NOT NULL DEFAULT 3,
    approval_threshold      NUMERIC(19, 4) NOT NULL DEFAULT 10000,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE invitation (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash   VARCHAR(64) NOT NULL UNIQUE,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at  TIMESTAMP WITH TIME ZONE,
    created_by   UUID,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE audit_event (
    id             UUID PRIMARY KEY,
    event_seq      BIGINT NOT NULL UNIQUE,
    actor_user_id  UUID,
    actor_email    VARCHAR(255),
    action         VARCHAR(100) NOT NULL,
    entity_type    VARCHAR(100) NOT NULL,
    entity_id      UUID,
    before_state   VARCHAR(4000),
    after_state    VARCHAR(4000),
    request_id     VARCHAR(64),
    ip             VARCHAR(64),
    prev_hash      VARCHAR(64),
    hash           VARCHAR(64) NOT NULL,
    occurred_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_audit_occurred ON audit_event (occurred_at);
CREATE INDEX ix_audit_entity ON audit_event (entity_type, entity_id);
CREATE INDEX ix_audit_actor ON audit_event (actor_user_id);
CREATE INDEX ix_user_property_property ON user_property (property_id);
CREATE INDEX ix_property_status ON property (status);
