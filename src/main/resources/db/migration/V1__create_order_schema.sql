CREATE TABLE inventory (
    sku varchar(64) PRIMARY KEY,
    available integer NOT NULL CHECK (available >= 0)
);
CREATE TABLE orders (
    id uuid PRIMARY KEY,
    owner varchar(255) NOT NULL,
    sku varchar(64) NOT NULL REFERENCES inventory(sku),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 1000),
    status varchar(16) NOT NULL CHECK (status IN ('RESERVED','CONFIRMED','CANCELLED')),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX orders_owner_created_idx ON orders(owner, created_at DESC, id DESC);
CREATE TABLE idempotency_keys (
    owner varchar(255) NOT NULL,
    request_key varchar(128) NOT NULL,
    sku varchar(64) NOT NULL,
    quantity integer NOT NULL,
    order_id uuid NOT NULL REFERENCES orders(id) DEFERRABLE INITIALLY DEFERRED,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(owner, request_key)
);
CREATE TABLE order_events (
    event_id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES orders(id),
    order_version bigint NOT NULL,
    event_type varchar(32) NOT NULL,
    payload jsonb NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(order_id, order_version)
);
