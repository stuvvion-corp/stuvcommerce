# Modelo de dominio actual (V1)

Todas las tablas pertenecen a un contexto y llevan `org_id`. Dinero: **céntimos enteros** (`bigint`) + moneda ISO-4217 (`char(3)`); nunca decimales de coma flotante. Identificadores: UUID (salvo `sku`, texto normalizado en mayúsculas).

| Contexto | Tabla | Invariantes en BD |
|---|---|---|
| catalog | `catalog_product` | `UNIQUE (org_id, sku)`, `price_cents >= 0` |
| inventory | `inventory_stock` | PK `(org_id, sku)`; `on_hand >= 0`, `reserved >= 0`, **`reserved <= on_hand`** |
| inventory | `inventory_reservation` | PK `(org_id, ref, sku)`; estado `RESERVED/RELEASED/COMMITTED`; `ref` = id de la saga (idempotencia) |
| orders | `orders_order`, `orders_line` | `UNIQUE (org_id, ref)`; estado `PENDING/CONFIRMED/CANCELLED`; líneas con nombre y precio **congelados** |
| payments | `payments_payment` | idempotente por saga; token de pago borrado al terminar |
| shipping | `shipping_shipment` | un envío por saga |
| saga | `saga_instance`, `saga_line`, `saga_step_log` | estado durable, `version` (bloqueo optimista), log solo de inserciones |
| outbox | `outbox_event` | índice parcial de pendientes (`published_at IS NULL`) |
| storefront | `storefront_key` | hash SHA-256 de la clave; la clave en claro solo se muestra al crearla |

## Reglas de negocio vigentes
- **Precio**: lo fija el servidor desde el catálogo al crear el pedido; el cliente solo envía SKU y cantidad.
- **Stock**: reservar = `UPDATE … WHERE on_hand - reserved >= qty` (atómico; todo-o-nada por pedido). Confirmar descuenta `on_hand` y `reserved`; liberar devuelve `reserved`.
- **Pedido**: `PENDING → CONFIRMED` (al finalizar la saga) o `PENDING → CANCELLED` (compensación). No hay otras transiciones.
- **Pago**: clave de idempotencia = id de saga; reembolso como compensación.
- **Límites del plan**: nº de productos (`ecommerce.products.max`) y pedidos por periodo (`ecommerce.orders.monthly`) vía `EntitlementsGate`.

## Brechas respecto al modelo objetivo
Variantes y atributos · categorías/colecciones/marcas · medios (referencias) · listas de precio y promociones · clientes, direcciones, cuentas B2B · carrito · impuestos · tarifas de envío · historial de estados de pedido · devoluciones · multi-tienda · multimoneda. Ver `roadmap/ROADMAP.md` (Fase 3).
