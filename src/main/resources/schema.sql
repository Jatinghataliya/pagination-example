CREATE TABLE products (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    category VARCHAR(120) NOT NULL,
    price NUMERIC(19, 4) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    created_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ NULL
);

CREATE INDEX idx_products_active_created_id
    ON products (created_at DESC, id DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_active_price_id
    ON products (price, id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_active_category_created_id
    ON products (lower(category), created_at DESC, id DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_active_category_price_id
    ON products (lower(category), price, id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_active_status_created_id
    ON products (status, created_at DESC, id DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_products_active_status_price_id
    ON products (status, price, id)
    WHERE deleted_at IS NULL;
