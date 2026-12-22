-- Observabilidad para el comerciante. Solo metadatos: sin cuerpos, sin IP y sin la ruta real, que puede llevar ids de compradores.
CREATE TABLE observability_request (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    org_id       uuid         NOT NULL,
    request_id   uuid         NOT NULL,
    method       varchar(8)   NOT NULL,
    route        varchar(200) NOT NULL,          -- patrón: /store/v1/carts/{id}
    status       smallint     NOT NULL,
    duration_ms  integer      NOT NULL,
    error_code   varchar(80),                    -- `code` del error, nunca el mensaje
    user_agent   varchar(255),
    created_at   timestamptz  NOT NULL
);
CREATE INDEX observability_request_org ON observability_request (org_id, created_at DESC);
CREATE INDEX observability_request_time ON observability_request (created_at);

-- Avisos de Nuvei contados por hora. La ruta es pública: contar en vez de guardar cada aviso impide llenar la tabla desde fuera.
CREATE TABLE payments_nuvei_notice (
    org_id   uuid        NOT NULL,
    hour     timestamptz NOT NULL,
    result   text        NOT NULL CHECK (result IN ('ACCEPTED','REJECTED','RETRY_LATER')),
    notices  bigint      NOT NULL,
    last_at  timestamptz NOT NULL,
    PRIMARY KEY (org_id, hour, result)
);

CREATE INDEX saga_instance_org_created ON saga_instance (org_id, created_at);
CREATE INDEX payments_payment_org_created ON payments_payment (org_id, created_at);
