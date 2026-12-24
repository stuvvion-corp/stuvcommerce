-- Callback idempotente de Flyway (se ejecuta tras cada migrate con el rol migrador, propietario del esquema).
-- El init de PostgreSQL crea stuvcommerce_app solo con CONNECT: los permisos sobre tablas se conceden aquí.
-- Sin DELETE ni TRUNCATE, salvo donde hace falta: líneas del carrito, direcciones del cliente (datos personales suprimibles), registro de peticiones (caduca),
-- variantes y categorías del catálogo, usos de un descuento (se devuelven si la compra falla)
-- datos fiscales del comprador (se borran al facturar) y códigos de recuperación (un solo uso). Si el rol no existe (dev, Testcontainers) no hace nada.
DO $grants$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'stuvcommerce_app') THEN
        GRANT USAGE ON SCHEMA public TO stuvcommerce_app;
        GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA public TO stuvcommerce_app;
        REVOKE DELETE, TRUNCATE ON ALL TABLES IN SCHEMA public FROM stuvcommerce_app;
        GRANT DELETE ON cart_item, customers_address, observability_request, catalog_variant, catalog_category, catalog_product_category, promotions_redemption, invoicing_buyer, customers_password_reset TO stuvcommerce_app;
        GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO stuvcommerce_app;
    END IF;
END
$grants$;
