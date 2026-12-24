-- Nota de crédito automática al reembolsar un pedido ya facturado.
ALTER TABLE invoicing_document
    ADD COLUMN credit_status          text CHECK (credit_status IN ('SENT','AUTHORIZED','REJECTED','MANUAL')),
    ADD COLUMN credit_external_id     uuid,
    ADD COLUMN credit_access_key      text,
    ADD COLUMN credit_error           text,
    ADD COLUMN credit_attempts        integer     NOT NULL DEFAULT 0,
    ADD COLUMN credit_round           integer     NOT NULL DEFAULT 0,
    ADD COLUMN credit_next_attempt_at timestamptz;
CREATE INDEX invoicing_credit_due ON invoicing_document (credit_next_attempt_at)
    WHERE credit_note_needed AND status = 'AUTHORIZED' AND (credit_status IS NULL OR credit_status = 'SENT');
