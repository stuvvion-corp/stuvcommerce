-- Catálogo con variantes, tarifas de envío, códigos de descuento y seguimiento del pedido.

-- ---------- catalog ----------
-- `catalog_product` pasa a ser la ficha; lo que se vende (SKU y precio) es la variante. Las columnas sku, price_cents y active quedan sin uso:
-- se conservan para poder volver a la versión anterior y se eliminarán en una migración posterior.
ALTER TABLE catalog_product ALTER COLUMN sku DROP NOT NULL;
ALTER TABLE catalog_product ALTER COLUMN price_cents DROP NOT NULL;
ALTER TABLE catalog_product ADD COLUMN slug            text;
ALTER TABLE catalog_product ADD COLUMN description     text  NOT NULL DEFAULT '';
ALTER TABLE catalog_product ADD COLUMN brand           text;
ALTER TABLE catalog_product ADD COLUMN status          text  NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','ACTIVE','ARCHIVED'));
ALTER TABLE catalog_product ADD COLUMN options         jsonb NOT NULL DEFAULT '[]';
ALTER TABLE catalog_product ADD COLUMN images          jsonb NOT NULL DEFAULT '[]';
ALTER TABLE catalog_product ADD COLUMN seo_title       text;
ALTER TABLE catalog_product ADD COLUMN seo_description text;
ALTER TABLE catalog_product ADD COLUMN search_text     text  NOT NULL DEFAULT '';   -- nombre, marca y SKU sin tildes ni mayúsculas
ALTER TABLE catalog_product ADD COLUMN updated_at      timestamptz;

-- El SKU es único por organización, pero dos SKU pueden dar el mismo slug (A.1 y A-1): los repetidos llevan un sufijo.
UPDATE catalog_product p SET
    slug = CASE WHEN s.n = 1 THEN s.base ELSE s.base || '-' || left(p.id::text, 8) END,
    status = CASE WHEN p.active THEN 'ACTIVE' ELSE 'DRAFT' END,
    search_text = translate(lower(p.name || ' ' || p.sku), 'áéíóúüñ', 'aeiouun'),
    updated_at = p.created_at
FROM (
    SELECT id, base, row_number() OVER (PARTITION BY org_id, base ORDER BY created_at, id) AS n
    FROM (SELECT id, org_id, created_at, coalesce(nullif(trim(BOTH '-' FROM regexp_replace(lower(sku), '[^a-z0-9]+', '-', 'g')), ''), 'producto') AS base FROM catalog_product) x
) s WHERE s.id = p.id;
ALTER TABLE catalog_product ALTER COLUMN slug SET NOT NULL;
ALTER TABLE catalog_product ALTER COLUMN updated_at SET NOT NULL;
CREATE UNIQUE INDEX catalog_product_slug ON catalog_product (org_id, slug);
CREATE INDEX catalog_product_recent ON catalog_product (org_id, created_at DESC, id);

CREATE TABLE catalog_variant (
    id                uuid PRIMARY KEY,
    org_id            uuid        NOT NULL,
    product_id        uuid        NOT NULL REFERENCES catalog_product (id) ON DELETE CASCADE,
    sku               text        NOT NULL,
    price_cents       bigint      NOT NULL CHECK (price_cents >= 0),
    compare_at_cents  bigint      CHECK (compare_at_cents > price_cents),
    option_values     text[]      NOT NULL DEFAULT '{}',
    image_url         text,
    active            boolean     NOT NULL DEFAULT true,
    position          integer     NOT NULL,
    UNIQUE (org_id, sku)
);
CREATE INDEX catalog_variant_product ON catalog_variant (product_id, position);
INSERT INTO catalog_variant (id, org_id, product_id, sku, price_cents, position) SELECT gen_random_uuid(), org_id, id, sku, price_cents, 0 FROM catalog_product;

CREATE TABLE catalog_category (
    id           uuid PRIMARY KEY,
    org_id       uuid        NOT NULL,
    parent_id    uuid,
    slug         text        NOT NULL,
    name         text        NOT NULL,
    description  text        NOT NULL DEFAULT '',
    image_url    text,
    position     integer     NOT NULL DEFAULT 0,
    UNIQUE (org_id, slug),
    UNIQUE (org_id, id),
    FOREIGN KEY (org_id, parent_id) REFERENCES catalog_category (org_id, id)
);
CREATE TABLE catalog_product_category (
    product_id   uuid NOT NULL REFERENCES catalog_product (id) ON DELETE CASCADE,
    category_id  uuid NOT NULL REFERENCES catalog_category (id) ON DELETE CASCADE,
    PRIMARY KEY (product_id, category_id)
);
CREATE INDEX catalog_product_category_category ON catalog_product_category (category_id);

-- ---------- shipping ----------
-- Sin países = todo el mundo; sin ciudades = todo el país. Las ciudades se guardan sin tildes ni mayúsculas.
CREATE TABLE shipping_rate (
    id                uuid PRIMARY KEY,
    org_id            uuid        NOT NULL,
    name              text        NOT NULL,
    currency          char(3)     NOT NULL,
    price_cents       bigint      NOT NULL CHECK (price_cents >= 0),
    free_from_cents   bigint      CHECK (free_from_cents > 0),
    countries         text[]      NOT NULL DEFAULT '{}',
    cities            text[]      NOT NULL DEFAULT '{}',
    min_days          integer     CHECK (min_days >= 0),
    max_days          integer     CHECK (max_days >= min_days),
    active            boolean     NOT NULL,
    position          integer     NOT NULL DEFAULT 0,
    created_at        timestamptz NOT NULL
);
CREATE INDEX shipping_rate_org ON shipping_rate (org_id, position);

ALTER TABLE shipping_shipment DROP CONSTRAINT shipping_shipment_status_check;
ALTER TABLE shipping_shipment ADD CONSTRAINT shipping_shipment_status_check CHECK (status IN ('CREATED','SHIPPED','DELIVERED','CANCELLED'));
ALTER TABLE shipping_shipment ADD COLUMN carrier      text;
ALTER TABLE shipping_shipment ADD COLUMN tracking_url text;
ALTER TABLE shipping_shipment ADD COLUMN shipped_at   timestamptz;
ALTER TABLE shipping_shipment ADD COLUMN delivered_at timestamptz;
-- Hasta ahora el número de guía se inventaba al crear el envío: no corresponde a ningún transportista.
UPDATE shipping_shipment SET tracking = NULL WHERE tracking LIKE 'STV-%';
CREATE INDEX shipping_shipment_order ON shipping_shipment (org_id, order_id);

-- ---------- promotions ----------
CREATE TABLE promotions_discount (
    id                  uuid PRIMARY KEY,
    org_id              uuid        NOT NULL,
    code                text        NOT NULL,
    kind                text        NOT NULL CHECK (kind IN ('PERCENT','FIXED','FREE_SHIPPING')),
    percent             integer     CHECK (percent BETWEEN 1 AND 100),
    amount_cents        bigint      CHECK (amount_cents > 0),
    currency            char(3),
    min_subtotal_cents  bigint      NOT NULL DEFAULT 0 CHECK (min_subtotal_cents >= 0),
    usage_limit         integer     CHECK (usage_limit > 0),
    once_per_customer   boolean     NOT NULL,
    starts_at           timestamptz,
    ends_at             timestamptz,
    active              boolean     NOT NULL,
    used                integer     NOT NULL DEFAULT 0 CHECK (used >= 0),
    created_at          timestamptz NOT NULL,
    UNIQUE (org_id, code),
    CHECK ((kind = 'PERCENT') = (percent IS NOT NULL)),
    CHECK ((kind = 'FIXED') = (amount_cents IS NOT NULL AND currency IS NOT NULL))
);
-- Un uso por compra (`ref` = id de la saga). Si la compra falla, la fila se borra y el uso se devuelve.
CREATE TABLE promotions_redemption (
    org_id          uuid        NOT NULL,
    ref             uuid        NOT NULL,
    discount_id     uuid        NOT NULL REFERENCES promotions_discount (id),
    customer_email  text        NOT NULL,
    created_at      timestamptz NOT NULL,
    PRIMARY KEY (org_id, ref)
);
CREATE INDEX promotions_redemption_customer ON promotions_redemption (discount_id, customer_email);

-- ---------- saga y pedido: importes congelados al iniciar la compra ----------
ALTER TABLE saga_line ADD COLUMN name       text;
ALTER TABLE saga_line ADD COLUMN unit_cents bigint;
UPDATE saga_line l SET name = p.name, unit_cents = p.price_cents FROM saga_instance s, catalog_product p WHERE s.id = l.saga_id AND p.org_id = s.org_id AND p.sku = l.sku;
UPDATE saga_line SET name = coalesce(name, sku), unit_cents = coalesce(unit_cents, 0);
ALTER TABLE saga_line ALTER COLUMN name SET NOT NULL;
ALTER TABLE saga_line ALTER COLUMN unit_cents SET NOT NULL;

ALTER TABLE saga_instance ADD COLUMN discount_cents  bigint NOT NULL DEFAULT 0 CHECK (discount_cents >= 0);
ALTER TABLE saga_instance ADD COLUMN discount_code   text;
ALTER TABLE saga_instance ADD COLUMN shipping_cents  bigint NOT NULL DEFAULT 0 CHECK (shipping_cents >= 0);
ALTER TABLE saga_instance ADD COLUMN shipping_method text;

ALTER TABLE orders_order ADD COLUMN discount_cents  bigint NOT NULL DEFAULT 0 CHECK (discount_cents >= 0);
ALTER TABLE orders_order ADD COLUMN discount_code   text;
ALTER TABLE orders_order ADD COLUMN shipping_cents  bigint NOT NULL DEFAULT 0 CHECK (shipping_cents >= 0);
ALTER TABLE orders_order ADD COLUMN shipping_method text;
ALTER TABLE orders_order DROP CONSTRAINT orders_order_status_check;
ALTER TABLE orders_order ADD CONSTRAINT orders_order_status_check CHECK (status IN ('PENDING','CONFIRMED','CANCELLED','REFUNDED'));
