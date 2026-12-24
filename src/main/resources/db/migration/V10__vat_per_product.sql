-- IVA propio de un producto (0, 5 o 15 %). NULL = el de la tienda. Los precios siguen incluyendo IVA.
ALTER TABLE catalog_product ADD COLUMN vat_percent smallint CHECK (vat_percent IN (0, 5, 15));
ALTER TABLE saga_line ADD COLUMN vat_percent smallint;
ALTER TABLE orders_line ADD COLUMN vat_percent smallint;
