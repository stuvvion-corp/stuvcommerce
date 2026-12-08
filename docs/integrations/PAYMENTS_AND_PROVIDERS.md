# Proveedores (puertos y adaptadores)

## Pagos — puerto `PaymentGateway`
Contrato exigido a cualquier adaptador real (Stripe, Nuvei, PayPal…):
1. **Idempotencia**: la misma clave (id de saga) devuelve el mismo cobro; nunca cobra dos veces.
2. `authorize/charge`, `void`, `refund` con referencia del proveedor.
3. **Confirmación solo por proveedor**: respuesta verificada o webhook con firma válida; el frontend nunca confirma un pago.
4. Webhooks: verificar firma, deduplicar por id de evento, tolerar desorden y retraso, responder 2xx rápido y procesar por saga.
5. Sin datos de tarjeta: tokenización en el navegador (campos alojados del proveedor).
6. Conciliación diaria: pagos del proveedor vs. `payments_payment`; discrepancias → intervención manual.
Selección: `PAYMENTS_GATEWAY` (`sandbox` hoy, único valor que arranca). El **orden acordado** para la pasarela real es Nuvei y después Stripe.

## Otros puertos previstos (sin implementación)
`ShippingProvider` (tarifas, etiquetas, tracking) · `TaxProvider` (cálculo y snapshots, país-agnóstico) · `NotificationSender` (correo del comprador) · `ErpConnector`/`CrmConnector` · `SearchProvider` · `ObjectStorage`. Cada uno con su adaptador aislado; el dominio no conoce proveedores.
