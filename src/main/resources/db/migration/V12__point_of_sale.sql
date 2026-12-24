-- Venta en el punto de venta: se cobra fuera de la pasarela (efectivo, datáfono o transferencia) y no hay envío. NULL = compra en línea.
ALTER TABLE saga_instance ADD COLUMN tender text CHECK (tender IN ('CASH','CARD_TERMINAL','TRANSFER'));
ALTER TABLE orders_order ADD COLUMN tender text CHECK (tender IN ('CASH','CARD_TERMINAL','TRANSFER'));
