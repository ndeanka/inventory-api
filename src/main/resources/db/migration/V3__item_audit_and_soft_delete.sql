ALTER TABLE items
    ADD COLUMN created_by VARCHAR(100),
    ADD COLUMN updated_by VARCHAR(100),
    ADD COLUMN deleted_by VARCHAR(100),
    ADD COLUMN deleted_at TIMESTAMPTZ;

-- A deleted item keeps its row, so only live rows compete for a SKU.
ALTER TABLE items DROP CONSTRAINT uk_items_sku;
CREATE UNIQUE INDEX uk_items_sku_live ON items (sku) WHERE deleted_at IS NULL;
