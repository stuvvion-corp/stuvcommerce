-- StuvCommerce — DEVELOPMENT seed. Idempotent.
-- Usage: psql "$DATABASE_URL" -v org_id=<uuid of the organization in Management> -f ops/seed/dev-seed.sql
-- The development store key is PUBLIC (it is in this file): DO NOT use it outside of development. Only its hash is stored.
\set ON_ERROR_STOP on
BEGIN;

INSERT INTO storefront_key (id, org_id, label, key_hash, created_at)
VALUES (gen_random_uuid(), :'org_id'::uuid, 'dev (public key example)',
        encode(sha256('sck_dev_only_do_not_use_in_production'::bytea), 'hex'), now())
ON CONFLICT (key_hash) DO NOTHING;

INSERT INTO catalog_product (id, org_id, slug, name, status, currency, search_text, created_at, updated_at) VALUES
  (gen_random_uuid(), :'org_id'::uuid, 'camiseta-m', 'Camiseta M', 'ACTIVE', 'USD', 'camiseta m tshirt-m', now(), now()),
  (gen_random_uuid(), :'org_id'::uuid, 'taza',       'Taza',       'ACTIVE', 'USD', 'taza mug-01', now(), now())
ON CONFLICT (org_id, slug) DO NOTHING;

INSERT INTO catalog_variant (id, org_id, product_id, sku, price_cents, position)
SELECT gen_random_uuid(), p.org_id, p.id, v.sku, v.price_cents, 0
FROM (VALUES ('camiseta-m', 'TSHIRT-M', 2500), ('taza', 'MUG-01', 1200)) AS v (slug, sku, price_cents)
JOIN catalog_product p ON p.org_id = :'org_id'::uuid AND p.slug = v.slug
ON CONFLICT (org_id, sku) DO NOTHING;

INSERT INTO inventory_stock (org_id, sku, on_hand, reserved) VALUES
  (:'org_id'::uuid, 'TSHIRT-M', 50, 0), (:'org_id'::uuid, 'MUG-01', 100, 0)
ON CONFLICT (org_id, sku) DO NOTHING;

COMMIT;
