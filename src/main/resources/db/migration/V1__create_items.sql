CREATE TABLE items (
    id              UUID PRIMARY KEY,
    sku             VARCHAR(64)  NOT NULL,
    name            VARCHAR(200) NOT NULL,
    quantity_on_hand INTEGER     NOT NULL CHECK (quantity_on_hand >= 0),
    unit_price      NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_items_sku UNIQUE (sku)
);

CREATE INDEX idx_items_name ON items (name);
