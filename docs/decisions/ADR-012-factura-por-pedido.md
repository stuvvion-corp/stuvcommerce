# ADR-012 — Factura electrónica por pedido
**Estado:** aceptada. Pendiente de validar con el contador y contra las pruebas del SRI.

- **Quién emite:** el servicio de facturación de STUVVION (`einvoicing`), a nombre del comercio, con su emisor, su firma y su punto de emisión. Commerce no firma ni habla con el SRI.
- **Autorización:** Commerce pide a Management un token de 120 s de la organización (`POST /api/v1/service/organization-tokens`), con una cuenta de servicio **propia** que solo tiene `organization-tokens:issue`. Ese scope vale para todas las organizaciones: su secreto se guarda y rota como una contraseña. La cuenta de entitlements no lo tiene.
- **Cuándo:** la factura se anota en la transacción que confirma el pedido y un planificador la envía. Un fallo nunca afecta a la venta. Clave de idempotencia `sc-{pedido}-{n}`; `n` sube solo al reintentar una que el SRI rechazó.
- **Comprador:** hasta USD 50 se puede facturar a consumidor final; por encima, el pago exige identificación (`billing`). Facturación envía el XML y el PDF al correo del pedido.
- **Importes:** los precios incluyen IVA y hay una sola tarifa por comercio (0, 5 o 15 %). Facturación calcula el IVA por línea, así que se buscan bases cuyo total sea lo cobrado. El céntimo que no cuadra pasa a otra línea o va en una línea «Ajuste de redondeo». **Esto lo debe confirmar el contador.**
- **Reembolso:** si la factura no se envió, se anula. Si ya se envió, StuvCommerce emite la nota de crédito por el total cuando la factura está autorizada (V8). Las de consumidor final no la admiten y quedan para el comercio. Para poder emitirla se conservan los datos del comprador hasta un año desde la autorización.
- **Datos personales:** los del comprador se borran al autorizarse o anularse la factura; los de compras no pagadas, a los 30 días.

**Sin reembolsos parciales** (decisión del titular, 2026-12-24): una compra se devuelve entera, para no descuadrar cobro, factura y nota de crédito.

**Pendiente:** IVA distinto por producto, forma de pago real (hoy siempre «19, tarjeta de crédito») y validar el número de cédula o RUC.
