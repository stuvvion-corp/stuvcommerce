# ADR-009 — Cobro real con la cuenta de cada comercio
**Estado:** aceptada. **Contrato:** https://developers.paymentez.com/api/ (consultado el 2026-12-22).
- **Cuenta por comercio:** el dinero va del comprador al comercio. STUVVION no recibe ni reparte fondos de terceros. Las claves de servidor se cifran (AES-256-GCM, atadas a la organización) con `PAYMENTS_CREDENTIALS_KEY`; los entornos TEST y LIVE son URL fijas de la configuración, nunca un dato del comercio.
- **Sin clave de idempotencia en Paymentez:** el pago se guarda como enviado **antes** de llamar. Si la respuesta se pierde queda `PENDING` y solo se resuelve consultando la transacción, con el aviso o por una persona. Nunca se reenvía, salvo que la conexión no llegara a abrirse. El reintento automático de Reactor Netty está desactivado para este cliente.
- **Avisos:** la firma (`stoken`) no cubre importe ni estado, así que el aviso solo indica qué transacción mirar; su estado se consulta a Nuvei. Se aceptan los dos algoritmos de Paymentez (HMAC-SHA256, por defecto en cuentas nuevas, y MD5).
- **`REVIEW`:** cobro con otro importe, duplicado o tardío. El comercio lo devuelve en el panel de Nuvei y el aviso lo pasa a `REFUNDED`.
- **IVA:** los precios lo incluyen; se desglosa con el porcentaje de la cuenta (un solo porcentaje por comercio hasta que exista el módulo de impuestos).

**No verificado:** ningún cobro contra el entorno de pruebas de Nuvei desde este servicio; las pruebas usan un servidor local con las respuestas documentadas. **No soportado:** reto 3DS interactivo (se trata como rechazo), pagos diferidos y reembolso desde el panel de Commerce.
