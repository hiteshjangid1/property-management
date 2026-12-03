-- Phase 1: document metadata. Bytes live in the storage adapter (local filesystem now, S3 later).

CREATE TABLE document (
    id              UUID PRIMARY KEY,
    owner_type      VARCHAR(30) NOT NULL,
    owner_id        UUID NOT NULL,
    classification  VARCHAR(40) NOT NULL,
    file_name       VARCHAR(255) NOT NULL,
    storage_key     VARCHAR(512) NOT NULL,
    mime_type       VARCHAR(100) NOT NULL,
    size_bytes      BIGINT NOT NULL,
    checksum        VARCHAR(64) NOT NULL,
    uploaded_by     UUID REFERENCES app_user (id),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_document_storage_key UNIQUE (storage_key)
);

CREATE INDEX ix_document_owner ON document (owner_type, owner_id);
CREATE INDEX ix_document_classification ON document (classification);
