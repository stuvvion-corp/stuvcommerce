-- StuvCommerce: una sola BD compartida, TODAS las tablas llevan org_id (organización de Management). Cada contexto es dueño de sus tablas;
-- ningún contexto lee las de otro (hablan por interfaces `api`), de modo que cualquier contexto puede pasar a su propia BD sin reescribir consultas.

CREATE TABLE catalog_product (
    id            uuid PRIMARY KEY,
    org_id        uuid        NOT NULL,
    sku           text        NOT NULL,
    name          text        NOT NULL,
    price_cents   bigint      NOT NULL CHECK (price_cents >= 0),
    currency      char(3)     NOT NULL,
    active        boolean     NOT NULL DEFAULT true,
    created_at    timestamptz NOT NULL,
    UNIQUE (org_id, sku)
);

CREATE TABLE inventory_stock (
    org_id    uuid   NOT NULL,
    sku       text   NOT NULL,
    on_hand   bigint NOT NULL DEFAULT 0 CHECK (on_hand >= 0),
    reserved  bigint NOT NULL DEFAULT 0 CHECK (reserved >= 0),
    PRIMARY KEY (org_id, sku),
    CHECK (reserved <= on_hand)               -- la BD impide sobreventa aunque falle la lógica
);

CREATE TABLE inventory_reservation (
    org_id    uuid        NOT NULL,
    ref       uuid        NOT NULL,            -- id de la saga: idempotencia
    sku       text        NOT NULL,
    quantity  integer     NOT NULL CHECK (quantity > 0),
    status    text        NOT NULL CHECK (status IN ('RESERVED','RELEASED','COMMITTED')),
    created_at timestamptz NOT NULL,
    PRIMARY KEY (org_id, ref, sku)
);

CREATE TABLE orders_order (
    id               uuid PRIMARY KEY,
    org_id           uuid        NOT NULL,
    ref              uuid        NOT NULL,     -- id de la saga: idempotencia
    status           text        NOT NULL CHECK (status IN ('PENDING','CONFIRMED','CANCELLED')),
    customer_email   text        NOT NULL,
    currency         char(3)     NOT NULL,
    total_cents      bigint      NOT NULL CHECK (total_cents >= 0),
    cancel_reason    text,
    created_at       timestamptz NOT NULL,
    updated_at       timestamptz NOT NULL,
    UNIQUE (org_id, ref)
);
CREATE INDEX orders_order_org_created ON orders_order (org_id, created_at DESC);

CREATE TABLE orders_line (
    order_id     uuid    NOT NULL REFERENCES orders_order (id) ON DELETE CASCADE,
    sku          text    NOT NULL,
    name         text    NOT NULL,
    quantity     integer NOT NULL CHECK (quantity > 0),
    unit_cents   bigint  NOT NULL CHECK (unit_cents >= 0),
    PRIMARY KEY (order_id, sku)
);

CREATE TABLE payments_payment (
    id            uuid PRIMARY KEY,
    org_id        uuid        NOT NULL,
    ref           uuid        NOT NULL,        -- id de la saga: idempotencia (también clave de idempotencia ante la pasarela)
    order_id      uuid        NOT NULL,
    amount_cents  bigint      NOT NULL CHECK (amount_cents >= 0),
    currency      char(3)     NOT NULL,
    status        text        NOT NULL CHECK (status IN ('CAPTURED','DECLINED','REFUNDED')),
    gateway_ref   text,
    detail        text,
    created_at    timestamptz NOT NULL,
    updated_at    timestamptz NOT NULL,
    UNIQUE (org_id, ref)
);

CREATE TABLE shipping_shipment (
    id          uuid PRIMARY KEY,
    org_id      uuid        NOT NULL,
    ref         uuid        NOT NULL,          -- id de la saga
    order_id    uuid        NOT NULL,
    status      text        NOT NULL CHECK (status IN ('CREATED','CANCELLED')),
    tracking    text,
    recipient   text        NOT NULL,
    line1       text        NOT NULL,
    city        text        NOT NULL,
    postal_code text        NOT NULL,
    country     char(2)     NOT NULL,
    created_at  timestamptz NOT NULL,
    UNIQUE (org_id, ref)
);

-- Saga de checkout: estado durable (sobrevive a reinicios del coordinador), con arrendamiento (lease) para que dos instancias no la ejecuten a la vez.
CREATE TABLE saga_instance (
    id               uuid PRIMARY KEY,
    org_id           uuid        NOT NULL,
    idempotency_key  text        NOT NULL,
    status           text        NOT NULL CHECK (status IN ('RUNNING','COMPENSATING','COMPLETED','COMPENSATED','MANUAL_INTERVENTION')),
    cursor_pos       integer     NOT NULL DEFAULT 0,       -- RUNNING: pasos hechos; COMPENSATING: pasos por compensar
    attempts         integer     NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL,
    failure_reason   text,
    resume_status    text        CHECK (resume_status IN ('RUNNING','COMPENSATING')),   -- dirección a retomar tras una intervención manual
    customer_email   text        NOT NULL,
    currency         char(3)     NOT NULL,
    payment_token    text,                                 -- opaco y de un solo uso; se borra al cerrar el paso de pago
    ship_recipient   text        NOT NULL,
    ship_line1       text        NOT NULL,
    ship_city        text        NOT NULL,
    ship_postal_code text        NOT NULL,
    ship_country     char(2)     NOT NULL,
    version          bigint      NOT NULL DEFAULT 0,
    created_at       timestamptz NOT NULL,
    updated_at       timestamptz NOT NULL,
    UNIQUE (org_id, idempotency_key)
);
CREATE INDEX saga_due ON saga_instance (next_attempt_at) WHERE status IN ('RUNNING','COMPENSATING');

CREATE TABLE saga_line (
    saga_id   uuid    NOT NULL REFERENCES saga_instance (id) ON DELETE CASCADE,
    sku       text    NOT NULL,
    quantity  integer NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (saga_id, sku)
);

-- Auditoría: cada transición (hacia delante y de compensación) queda registrada; nunca se borra ni se actualiza.
CREATE TABLE saga_step_log (
    id         bigserial PRIMARY KEY,
    saga_id    uuid        NOT NULL REFERENCES saga_instance (id) ON DELETE CASCADE,
    step       text        NOT NULL,
    direction  text        NOT NULL CHECK (direction IN ('FORWARD','COMPENSATE')),
    outcome    text        NOT NULL CHECK (outcome IN ('DONE','RETRY','FAILED')),
    detail     text,
    at         timestamptz NOT NULL
);
CREATE INDEX saga_step_log_saga ON saga_step_log (saga_id, id);

-- Transactional Outbox: el evento se escribe en la MISMA transacción que el cambio de estado; un relé lo publica después (al-menos-una-vez).
CREATE TABLE outbox_event (
    id            uuid PRIMARY KEY,
    org_id        uuid        NOT NULL,
    aggregate_id  uuid        NOT NULL,
    type          text        NOT NULL,
    payload       text        NOT NULL,
    created_at    timestamptz NOT NULL,
    published_at  timestamptz
);
CREATE INDEX outbox_pending ON outbox_event (created_at) WHERE published_at IS NULL;

-- Claves de tienda (storefront): solo se guarda el hash SHA-256; el valor en claro se muestra una vez al crearla.
CREATE TABLE storefront_key (
    id          uuid PRIMARY KEY,
    org_id      uuid        NOT NULL,
    label       text        NOT NULL,
    key_hash    text        NOT NULL UNIQUE,
    created_at  timestamptz NOT NULL,
    revoked_at  timestamptz
);
CREATE INDEX storefront_key_org ON storefront_key (org_id);
