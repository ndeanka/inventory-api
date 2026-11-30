CREATE TABLE stock_movements (
    id              UUID PRIMARY KEY,
    organization_id UUID         NOT NULL REFERENCES organizations (id),
    item_id         UUID         NOT NULL REFERENCES items (id),
    delta           INTEGER      NOT NULL,
    quantity_after  INTEGER      NOT NULL CHECK (quantity_after >= 0),
    reason          VARCHAR(32)  NOT NULL CHECK (reason IN ('OPENING', 'ADJUSTMENT')),
    actor           VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_stock_movements_org_item ON stock_movements (organization_id, item_id, created_at DESC);

-- Opening balance for existing items, so the ledger sums to the current quantity.
INSERT INTO stock_movements (id, organization_id, item_id, delta, quantity_after, reason, actor, created_at)
SELECT gen_random_uuid(), organization_id, id, quantity_on_hand, quantity_on_hand, 'OPENING', 'migration', created_at
FROM items;

CREATE FUNCTION reject_stock_movement_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'stock_movements is append-only';
END;
$$;

CREATE TRIGGER trg_stock_movements_append_only
    BEFORE UPDATE OR DELETE ON stock_movements
    FOR EACH ROW EXECUTE FUNCTION reject_stock_movement_change();
