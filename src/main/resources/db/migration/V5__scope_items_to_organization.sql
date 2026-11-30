ALTER TABLE items ADD COLUMN organization_id UUID;

UPDATE items SET organization_id = '11111111-1111-4111-8111-111111111111';

ALTER TABLE items ALTER COLUMN organization_id SET NOT NULL;
ALTER TABLE items
    ADD CONSTRAINT fk_items_organization FOREIGN KEY (organization_id) REFERENCES organizations (id);

DROP INDEX uk_items_sku_live;
DROP INDEX idx_items_name;

CREATE UNIQUE INDEX uk_items_org_sku_live ON items (organization_id, sku) WHERE deleted_at IS NULL;
CREATE INDEX idx_items_org_created ON items (organization_id, created_at DESC, id) WHERE deleted_at IS NULL;
CREATE INDEX idx_items_org_name ON items (organization_id, name, id) WHERE deleted_at IS NULL;
CREATE INDEX idx_items_org_price ON items (organization_id, unit_price, id) WHERE deleted_at IS NULL;
CREATE INDEX idx_items_org_quantity ON items (organization_id, quantity_on_hand, id) WHERE deleted_at IS NULL;

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_items_sku_trgm ON items USING gin (lower(sku) gin_trgm_ops);
CREATE INDEX idx_items_name_trgm ON items USING gin (lower(name) gin_trgm_ops);
