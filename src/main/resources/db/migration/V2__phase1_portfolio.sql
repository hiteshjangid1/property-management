-- Phase 1: buildings, units, owners, ownership shares and richer property defaults.

ALTER TABLE property ADD COLUMN late_fee_flat NUMERIC(19, 4) NOT NULL DEFAULT 0;
ALTER TABLE property ADD COLUMN late_fee_pct NUMERIC(5, 2) NOT NULL DEFAULT 0;
ALTER TABLE property ADD COLUMN notice_days INT NOT NULL DEFAULT 30;
ALTER TABLE property ADD COLUMN amenities VARCHAR(1000);

ALTER TABLE company ADD COLUMN signatory_name VARCHAR(255);
ALTER TABLE company ADD COLUMN signatory_designation VARCHAR(100);

CREATE TABLE building (
    id           UUID PRIMARY KEY,
    property_id  UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    name         VARCHAR(255) NOT NULL,
    floors       INT,
    year_built   INT,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_building_property_name UNIQUE (property_id, name)
);

CREATE TABLE owner (
    id                UUID PRIMARY KEY,
    entity_type       VARCHAR(30) NOT NULL,
    legal_name        VARCHAR(255) NOT NULL,
    contact_name      VARCHAR(255),
    email             VARCHAR(255),
    phone             VARCHAR(20),
    pan_enc           VARCHAR(255),
    gstin             VARCHAR(20),
    payout_details    VARCHAR(4000),
    status            VARCHAR(20) NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE unit (
    id            UUID PRIMARY KEY,
    property_id   UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    building_id   UUID REFERENCES building (id),
    label         VARCHAR(100) NOT NULL,
    beds          INT NOT NULL DEFAULT 0,
    baths         NUMERIC(3, 1) NOT NULL DEFAULT 0,
    sqft          INT,
    market_rent   NUMERIC(19, 4) NOT NULL,
    status        VARCHAR(20) NOT NULL,
    furnishing    VARCHAR(30) NOT NULL DEFAULT 'UNFURNISHED',
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_unit_property_label UNIQUE (property_id, label)
);

CREATE TABLE ownership (
    id              UUID PRIMARY KEY,
    owner_id        UUID NOT NULL REFERENCES owner (id),
    property_id     UUID NOT NULL REFERENCES property (id) ON DELETE CASCADE,
    unit_id         UUID REFERENCES unit (id),
    share_pct       NUMERIC(7, 4) NOT NULL,
    effective_from  DATE NOT NULL,
    effective_to    DATE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_building_property ON building (property_id);
CREATE INDEX ix_unit_property ON unit (property_id);
CREATE INDEX ix_unit_building ON unit (building_id);
CREATE INDEX ix_unit_status ON unit (status);
CREATE INDEX ix_owner_legal_name ON owner (legal_name);
CREATE INDEX ix_ownership_property ON ownership (property_id);
CREATE INDEX ix_ownership_owner ON ownership (owner_id);
CREATE INDEX ix_ownership_unit ON ownership (unit_id);
