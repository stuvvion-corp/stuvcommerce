-- Multi-store (Documento Maestro §2.2, §3.3, §5.1): una organización administra N tiendas.
-- Una tienda NO es una organización ni un canal. Sin FK hacia otros contextos (cada contexto puede migrar a su propia BD).

CREATE TABLE store_store (
    id                uuid PRIMARY KEY,
    org_id            uuid        NOT NULL,
    code              text        NOT NULL CHECK (code ~ '^[a-z0-9][a-z0-9-]{1,39}$'),   -- identificador estable y legible (subdominio futuro)
    name              text        NOT NULL CHECK (length(name) BETWEEN 1 AND 120),
    status            text        NOT NULL CHECK (status IN ('ACTIVE','INACTIVE')),
    default_currency  char(3)     NOT NULL,
    default_locale    text        NOT NULL,
    timezone          text        NOT NULL,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL,
    UNIQUE (org_id, code),
    UNIQUE (org_id, id)                                                                   -- permite FKs compuestas (org_id, store_id) dentro del contexto
);
CREATE INDEX store_store_org ON store_store (org_id, created_at);

-- Las claves de tienda pasan a poder vincularse a una tienda concreta. NULL = clave de organización (comportamiento previo, compatible).
ALTER TABLE storefront_key ADD COLUMN store_id uuid;
CREATE INDEX storefront_key_store ON storefront_key (org_id, store_id);
