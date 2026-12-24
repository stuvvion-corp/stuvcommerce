-- Clientes de empresa (B2B): descuento fijo y compra a crédito.
CREATE TABLE customers_trade (
    org_id             uuid        NOT NULL,
    customer_id        uuid        NOT NULL,
    company_name       text        NOT NULL,
    discount_percent   integer     NOT NULL CHECK (discount_percent BETWEEN 0 AND 90),
    credit_days        integer     NOT NULL CHECK (credit_days BETWEEN 0 AND 180),
    credit_limit_cents bigint      NOT NULL CHECK (credit_limit_cents >= 0),
    currency           char(3)     NOT NULL,
    updated_at         timestamptz NOT NULL,
    PRIMARY KEY (org_id, customer_id)
);

-- Lo que se compró a crédito (ref = id de la saga). Debe mientras no esté cobrado (settled_at) ni anulado (released_at).
CREATE TABLE customers_charge (
    org_id       uuid        NOT NULL,
    ref          uuid        NOT NULL,
    customer_id  uuid        NOT NULL,
    amount_cents bigint      NOT NULL CHECK (amount_cents > 0),
    currency     char(3)     NOT NULL,
    due_at       timestamptz NOT NULL,
    created_at   timestamptz NOT NULL,
    settled_at   timestamptz,
    released_at  timestamptz,
    PRIMARY KEY (org_id, ref)
);
CREATE INDEX customers_charge_customer ON customers_charge (org_id, customer_id, created_at DESC);
