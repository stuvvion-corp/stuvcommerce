# ADR-011 — Correos de los pedidos
**Estado:** aceptada.
- **Qué se envía:** al comprador, cuando su pedido se confirma, se envía, se entrega o se reembolsa; al comercio, cuando entra un pedido nuevo. El comercio puede apagar cada grupo.
- **Cola propia, no el outbox:** el correo se guarda en `notifications_mail` dentro de la transacción que cambia el pedido. Si la transacción falla, no hay correo. El outbox es de los eventos hacia Management y tiene otro ritmo de reintentos.
- **Sin repetidos:** un correo por pedido y tipo (`UNIQUE`), y la misma `Idempotency-Key` en cada intento.
- **Reintentos:** a 1, 5, 30, 120 y 480 minutos. Un fallo del correo nunca afecta al pedido.
- **Datos personales:** al enviarse se borran el destinatario y el contenido; queda solo que se envió.
- **Remitente:** la dirección es de la plataforma (`MAIL_FROM`) con el nombre de la tienda; las respuestas van al comercio. Enviar desde el dominio de cada comercio exige verificarlo en Resend y queda para más adelante.
- **Sin proveedor configurado** no se encola nada, para no enviar de golpe correos viejos el día que se configure.

**Pendiente:** carritos abandonados (necesitan consentimiento del comprador y enlace de baja), plantillas editables y dominio propio por comercio.
