-- Pasarelas en las que el comprador paga fuera de la tienda: dónde paga mientras el pago sigue pendiente.
ALTER TABLE payments_payment ADD COLUMN redirect_url text;
