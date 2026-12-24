# ADR-013 — Tarjetas regalo, caja, clientes de empresa y otras monedas
**Estado:** aceptada. Pendiente de revisar con el contador.

- **Tarjeta regalo:** es una forma de pago, no un descuento. El IVA y la factura se calculan sobre el total de la compra. El código se muestra una sola vez al emitirla y solo se guarda su SHA-256. Si la compra falla o se reembolsa, el saldo vuelve. La venta de la tarjeta en sí se cobra fuera del sistema.
- **Caja:** `POST /api/v1/admin/pos/sales` usa la misma saga que la tienda, sin envío. Efectivo, datáfono y transferencia se anotan como pagos fuera de la pasarela (`pos:<forma>`). No envía correos de pedido. La venta lleva `Idempotency-Key`.
- **Clientes de empresa:** condiciones sobre una cuenta existente: descuento propio, días de crédito y cupo. El descuento no se suma a un código: se aplica el mayor. Una deuda vencida bloquea nuevas compras a crédito. El propietario marca cada cargo como cobrado. El crédito y el descuento de empresa solo aplican en la tienda, no en la caja.
- **Otras monedas:** el comercio escribe las tasas y la tienda muestra un precio orientativo. Se cobra y se factura en la moneda de la tienda.

**Pendiente:** forma de pago SRI y plazo para ventas a crédito y con tarjeta regalo, envío de la tarjeta por correo, cotizaciones y aprobaciones B2B.
