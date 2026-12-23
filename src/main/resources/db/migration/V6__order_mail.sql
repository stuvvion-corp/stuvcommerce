-- Correos de los pedidos. Cola propia (no el outbox): si el proveedor de correo cae, los demás eventos siguen saliendo.
CREATE TABLE notifications_mail (
    id               uuid PRIMARY KEY,
    org_id           uuid        NOT NULL,
    order_id         uuid        NOT NULL,
    kind             text        NOT NULL CHECK (kind IN ('CONFIRMED','SHIPPED','DELIVERED','REFUNDED','NEW_ORDER')),
    status           text        NOT NULL CHECK (status IN ('PENDING','SENT','FAILED')),
    sender_name      text        NOT NULL,
    -- Datos personales: se vacían al enviarlo o al desistir.
    recipient        text,
    reply_to         text,
    subject          text,
    html             text,
    body_text        text,
    attempts         integer     NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL,
    created_at       timestamptz NOT NULL,
    closed_at        timestamptz,
    UNIQUE (org_id, order_id, kind)
);
CREATE INDEX notifications_mail_due ON notifications_mail (next_attempt_at) WHERE status = 'PENDING';

CREATE TABLE notifications_settings (
    org_id           uuid PRIMARY KEY,
    contact_email    text,
    sender_name      text,
    customer_emails  boolean     NOT NULL,
    merchant_emails  boolean     NOT NULL,
    updated_at       timestamptz NOT NULL
);
