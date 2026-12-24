-- Compras que no cobra la pasarela: en el mostrador (efectivo, datáfono o transferencia, sin envío) o a crédito (ACCOUNT). NULL = pago en línea.
ALTER TABLE saga_instance ADD COLUMN tender text CHECK (tender IN ('CASH','CARD_TERMINAL','TRANSFER','ACCOUNT'));
ALTER TABLE orders_order ADD COLUMN tender text CHECK (tender IN ('CASH','CARD_TERMINAL','TRANSFER','ACCOUNT'));
