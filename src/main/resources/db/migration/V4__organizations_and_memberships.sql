CREATE TABLE organizations (
    id             UUID PRIMARY KEY,
    name           VARCHAR(200) NOT NULL,
    license_number VARCHAR(64),
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL
);

CREATE TABLE users (
    id          UUID PRIMARY KEY,
    idp_subject VARCHAR(200) NOT NULL UNIQUE,
    email       VARCHAR(320),
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL
);

CREATE TABLE memberships (
    organization_id UUID        NOT NULL REFERENCES organizations (id),
    user_id         UUID        NOT NULL REFERENCES users (id),
    role            VARCHAR(20) NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'PHARMACIST', 'STAFF', 'VIEWER')),
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (organization_id, user_id)
);

CREATE INDEX idx_memberships_user ON memberships (user_id, status);

-- Default organization for the existing single-tenant data, plus the demo sign-in.
INSERT INTO organizations (id, name, status, created_at, updated_at)
VALUES ('11111111-1111-4111-8111-111111111111', 'Default organization', 'ACTIVE', now(), now());

INSERT INTO users (id, idp_subject, created_at, updated_at)
VALUES ('22222222-2222-4222-8222-222222222222', 'demo', now(), now());

INSERT INTO memberships (organization_id, user_id, role, status, created_at, updated_at)
VALUES ('11111111-1111-4111-8111-111111111111', '22222222-2222-4222-8222-222222222222', 'OWNER', 'ACTIVE', now(), now());
