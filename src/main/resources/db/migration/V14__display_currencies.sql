-- Monedas en las que la tienda muestra precios orientativos, con la tasa que fija el comercio. Se cobra siempre en la moneda de la tienda.
ALTER TABLE store_store ADD COLUMN display_rates text NOT NULL DEFAULT '';
