-- Factura electrónica de los pedidos (la emite el servicio de facturación de STUVVION en nombre del comercio).
CREATE TABLE invoicing_settings (
    org_id             uuid PRIMARY KEY,
    enabled            boolean     NOT NULL,
    emission_point_id  uuid,
    vat_percent        integer     NOT NULL CHECK (vat_percent IN (0,5,15)),
    updated_at         timestamptz NOT NULL
);

-- Datos fiscales que escribió el comprador, desde que empieza la compra hasta que se paga (se borran; como mucho 30 días).
CREATE TABLE invoicing_buyer (
    org_id      uuid        NOT NULL,
    ref         uuid        NOT NULL,
    id_type     text        NOT NULL CHECK (id_type IN ('RUC','CEDULA','PASSPORT','FOREIGN_ID')),
    id_number   text        NOT NULL,
    name        text        NOT NULL,
    address     text,
    created_at  timestamptz NOT NULL,
    PRIMARY KEY (org_id, ref)
);

CREATE TABLE invoicing_document (
    order_id            uuid PRIMARY KEY,
    org_id              uuid        NOT NULL,
    status              text        NOT NULL CHECK (status IN ('PENDING','SENT','AUTHORIZED','REJECTED','CANCELLED')),
    -- Lo que se envía a facturación. Lleva datos personales: se vacía al autorizarse o anularse.
    request             text,
    external_id         uuid,
    access_key          text,
    error               text,
    credit_note_needed  boolean     NOT NULL DEFAULT false,
    attempts            integer     NOT NULL DEFAULT 0,
    -- Sube al reintentar una factura que el SRI rechazó: es otra emisión, con otra clave de idempotencia.
    round               integer     NOT NULL DEFAULT 0,
    next_attempt_at     timestamptz NOT NULL,
    created_at          timestamptz NOT NULL,
    updated_at          timestamptz NOT NULL
);
CREATE INDEX invoicing_document_due ON invoicing_document (next_attempt_at) WHERE status IN ('PENDING','SENT');
