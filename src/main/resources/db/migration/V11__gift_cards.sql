-- Tarjetas regalo: un saldo que el comercio emite y el comprador gasta como forma de pago. El código no se guarda, solo su hash.
CREATE TABLE giftcards_card (
    id            uuid PRIMARY KEY,
    org_id        uuid        NOT NULL,
    code_hash     text        NOT NULL,
    code_last4    text        NOT NULL,
    currency      char(3)     NOT NULL,
    initial_cents bigint      NOT NULL CHECK (initial_cents > 0),
    balance_cents bigint      NOT NULL CHECK (balance_cents >= 0 AND balance_cents <= initial_cents),
    active        boolean     NOT NULL DEFAULT true,
    expires_at    timestamptz,
    note          text,
    created_at    timestamptz NOT NULL,
    UNIQUE (org_id, code_hash)
);

-- Lo gastado y lo devuelto por cada compra (ref = id de la saga). La clave impide gastar o devolver dos veces.
CREATE TABLE giftcards_movement (
    org_id       uuid        NOT NULL,
    ref          uuid        NOT NULL,
    kind         text        NOT NULL CHECK (kind IN ('REDEEM','RETURN')),
    card_id      uuid        NOT NULL REFERENCES giftcards_card (id),
    amount_cents bigint      NOT NULL CHECK (amount_cents > 0),
    created_at   timestamptz NOT NULL,
    PRIMARY KEY (org_id, ref, kind)
);

ALTER TABLE saga_instance ADD COLUMN gift_card_cents bigint NOT NULL DEFAULT 0;
ALTER TABLE orders_order ADD COLUMN gift_card_cents bigint NOT NULL DEFAULT 0;
