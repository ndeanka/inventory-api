-- No row-level security: acceptance looks the invitation up by token hash before any organization is bound.
-- Every other invitation query filters by organization in the service layer.
CREATE TABLE invitations (
    id              UUID PRIMARY KEY,
    organization_id UUID         NOT NULL REFERENCES organizations (id),
    email           VARCHAR(320) NOT NULL,
    role            VARCHAR(20)  NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'PHARMACIST', 'STAFF', 'VIEWER')),
    token_hash      VARCHAR(64)  NOT NULL UNIQUE,
    status          VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED')),
    expires_at      TIMESTAMPTZ  NOT NULL,
    accepted_at     TIMESTAMPTZ,
    invited_by      VARCHAR(200) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_invitations_pending_email ON invitations (organization_id, email) WHERE status = 'PENDING';
CREATE INDEX idx_invitations_org_status ON invitations (organization_id, status, expires_at);

GRANT SELECT, INSERT, UPDATE, DELETE ON invitations TO inventory_app;
