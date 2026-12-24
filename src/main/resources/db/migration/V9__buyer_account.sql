-- Recuperar la contraseña con un código por correo, y aviso de carrito abandonado con permiso del comprador.
CREATE TABLE customers_password_reset (
    org_id       uuid        NOT NULL,
    customer_id  uuid        NOT NULL,
    code_hash    text        NOT NULL,
    attempts     integer     NOT NULL DEFAULT 0,
    expires_at   timestamptz NOT NULL,
    created_at   timestamptz NOT NULL,
    PRIMARY KEY (org_id, customer_id),
    FOREIGN KEY (org_id, customer_id) REFERENCES customers_customer (org_id, id)
);

ALTER TABLE customers_customer ADD COLUMN cart_reminders boolean NOT NULL DEFAULT false;
ALTER TABLE notifications_settings ADD COLUMN cart_reminders boolean NOT NULL DEFAULT false;
ALTER TABLE cart_cart ADD COLUMN reminded_at timestamptz;
CREATE INDEX cart_cart_idle ON cart_cart (updated_at) WHERE status = 'OPEN' AND customer_id IS NOT NULL AND reminded_at IS NULL;

-- order_id es la referencia del correo: el pedido, el carrito o, al recuperar la contraseña, un id nuevo en cada envío.
ALTER TABLE notifications_mail DROP CONSTRAINT notifications_mail_kind_check;
ALTER TABLE notifications_mail ADD CONSTRAINT notifications_mail_kind_check
    CHECK (kind IN ('CONFIRMED','SHIPPED','DELIVERED','REFUNDED','NEW_ORDER','PASSWORD_RESET','CART_REMINDER'));
