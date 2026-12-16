CREATE TABLE account (
    rut VARCHAR(16) PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    full_name VARCHAR(160) NOT NULL,
    email VARCHAR(254) NOT NULL DEFAULT '',
    profile VARCHAR(8) NOT NULL CHECK (profile IN ('FUN','ADM','JEF','RRHH','SYS','TIC','SUP')),
    assigned_center VARCHAR(160),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE document (
    id BIGSERIAL PRIMARY KEY,
    owner_rut VARCHAR(16) NOT NULL REFERENCES account(rut),
    uploaded_by_rut VARCHAR(16) NOT NULL REFERENCES account(rut),
    assigned_center VARCHAR(160),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    format VARCHAR(8) NOT NULL CHECK (format IN ('PDF','JPG','PNG')),
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDIENTE','VIGENTE','APROBADO','RECHAZADO','PENDIENTE_CORRECCION','VENCIDO')),
    category VARCHAR(120),
    description VARCHAR(1000),
    object_key VARCHAR(80) NOT NULL UNIQUE,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    review_comment VARCHAR(1000),
    reviewed_by_rut VARCHAR(16) REFERENCES account(rut),
    reviewed_at TIMESTAMPTZ
);
CREATE INDEX document_owner_status_idx ON document(owner_rut, status, uploaded_at DESC);
CREATE INDEX document_center_status_idx ON document(assigned_center, status, uploaded_at DESC);
