-- Clientes, carrito y cobro real por comercio. Sin FK entre contextos: cada uno es dueño de sus tablas y habla con los demás por su `api`.

-- ---------- customers ----------
-- Un cliente es de UNA organización. Sin `password_hash` = comprador invitado (compró sin crear cuenta).
CREATE TABLE customers_customer (
    id               uuid PRIMARY KEY,
    org_id           uuid        NOT NULL,
    email            text        NOT NULL CHECK (email = lower(email)),
    name             text        NOT NULL,
    phone            text,
    password_hash    text,
    failed_attempts  integer     NOT NULL DEFAULT 0,
    locked_until     timestamptz,
    erased_at        timestamptz,                      -- supresión de datos personales: la fila queda anónima
    created_at       timestamptz NOT NULL,
    updated_at       timestamptz NOT NULL,
    UNIQUE (org_id, email),
    UNIQUE (org_id, id)
);
CREATE INDEX customers_customer_created ON customers_customer (org_id, created_at DESC, id) WHERE erased_at IS NULL;

CREATE TABLE customers_address (
    id           uuid PRIMARY KEY,
    org_id       uuid        NOT NULL,
    customer_id  uuid        NOT NULL,
    label        text        NOT NULL,
    recipient    text        NOT NULL,
    line1        text        NOT NULL,
    city         text        NOT NULL,
    postal_code  text        NOT NULL,
    country      char(2)     NOT NULL,
    is_default   boolean     NOT NULL DEFAULT false,
    created_at   timestamptz NOT NULL,
    FOREIGN KEY (org_id, customer_id) REFERENCES customers_customer (org_id, id)
);
CREATE INDEX customers_address_owner ON customers_address (org_id, customer_id);
CREATE UNIQUE INDEX customers_address_one_default ON customers_address (org_id, customer_id) WHERE is_default;

-- Sesiones de comprador: solo el hash SHA-256 del token.
CREATE TABLE customers_session (
    token_hash   text PRIMARY KEY,
    org_id       uuid        NOT NULL,
    customer_id  uuid        NOT NULL,
    created_at   timestamptz NOT NULL,
    expires_at   timestamptz NOT NULL,
    revoked_at   timestamptz,
    FOREIGN KEY (org_id, customer_id) REFERENCES customers_customer (org_id, id)
);
CREATE INDEX customers_session_owner ON customers_session (org_id, customer_id);

-- ---------- carts ----------
-- CHECKOUT = hay una compra en curso con este carrito: no se edita ni se puede pagar por segunda vez.
CREATE TABLE cart_cart (
    id           uuid PRIMARY KEY,
    org_id       uuid        NOT NULL,
    store_id     uuid,
    customer_id  uuid,
    currency     char(3)     NOT NULL,
    status       text        NOT NULL CHECK (status IN ('OPEN','CHECKOUT','CONVERTED','MERGED')),
    checkout_id  uuid,
    created_at   timestamptz NOT NULL,
    updated_at   timestamptz NOT NULL
);
CREATE INDEX cart_cart_org ON cart_cart (org_id, updated_at DESC);
CREATE UNIQUE INDEX cart_cart_checkout ON cart_cart (org_id, checkout_id) WHERE checkout_id IS NOT NULL;
-- Un cliente tiene como mucho un carrito abierto por tienda y moneda (NULLS NOT DISTINCT: también sin tienda).
CREATE UNIQUE INDEX cart_cart_customer_open ON cart_cart (org_id, customer_id, store_id, currency) NULLS NOT DISTINCT
    WHERE status = 'OPEN' AND customer_id IS NOT NULL;

CREATE TABLE cart_item (
    cart_id    uuid        NOT NULL REFERENCES cart_cart (id),
    sku        text        NOT NULL,
    quantity   integer     NOT NULL CHECK (quantity BETWEEN 1 AND 1000),
    added_at   timestamptz NOT NULL,
    PRIMARY KEY (cart_id, sku)
);

-- ---------- cliente en el pedido y en el checkout ----------
-- Solo se rellena si compró con la sesión iniciada: un correo escrito a mano no da acceso al historial de nadie.
ALTER TABLE saga_instance ADD COLUMN customer_id uuid;
ALTER TABLE orders_order  ADD COLUMN customer_id uuid;
CREATE INDEX orders_order_customer ON orders_order (org_id, customer_id, created_at DESC) WHERE customer_id IS NOT NULL;
CREATE INDEX orders_order_email ON orders_order (org_id, customer_email, created_at DESC);

-- ---------- payments ----------
-- PENDING: intento registrado ANTES de llamar a la pasarela. Si `sent`, pudo haberse cobrado: nunca se reenvía a ciegas.
-- REVIEW: la pasarela cobró algo que no cuadra con el pedido (importe distinto o cobro tardío): lo resuelve una persona.
ALTER TABLE payments_payment DROP CONSTRAINT payments_payment_status_check;
ALTER TABLE payments_payment ADD CONSTRAINT payments_payment_status_check CHECK (status IN ('PENDING','CAPTURED','DECLINED','REFUNDED','REVIEW'));
ALTER TABLE payments_payment ADD COLUMN sent boolean NOT NULL DEFAULT false;
CREATE INDEX payments_payment_attention ON payments_payment (org_id, created_at DESC) WHERE status IN ('PENDING','REVIEW');

-- Cuenta de Nuvei (Paymentez) de cada comercio: el dinero va del comprador al comercio. Las claves de servidor van cifradas (AES-256-GCM).
CREATE TABLE payments_nuvei_account (
    org_id           uuid PRIMARY KEY,
    environment      text        NOT NULL CHECK (environment IN ('TEST','LIVE')),
    app_code         text        NOT NULL,
    app_key_cipher   text        NOT NULL,
    client_app_code  text        NOT NULL,
    client_app_key   text        NOT NULL,              -- pública por diseño: la usa el SDK en el navegador
    vat_percent      numeric(5,2) NOT NULL CHECK (vat_percent >= 0 AND vat_percent < 100),
    enabled          boolean     NOT NULL,
    updated_at       timestamptz NOT NULL
);
