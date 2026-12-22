# Fronteras de módulos

Regla única: **un módulo solo conoce el paquete `api` de otro**. ArchUnit lo hace cumplir (`ArchitectureTest`). Cada módulo es dueño de sus tablas (prefijo `<modulo>_`). El dominio no depende de Spring ni de R2DBC.

| Módulo | Hoy | Dueño de | Expone (`api`) | Consume | Notas |
|---|---|---|---|---|---|
| `catalog` | ✔ (plano) | producto, (futuro: variantes, categorías, medios) | `CatalogApi` (precio y datos de venta por SKU) | `entitlements` | Identidad de producto separada de oferta/precio (Fase 3) |
| `pricing` | ✘ | listas de precio, promociones | `PricingApi.quote()` determinista | `catalog` | El cliente nunca envía precios |
| `inventory` | ✔ | stock, reservas, (futuro: almacenes, movimientos) | `InventoryApi` (reservar/liberar/confirmar) | — | Reserva atómica; `CHECK` en BD |
| `customers` | ✔ | clientes, direcciones, sesiones (futuro: cuentas B2B) | `CustomersApi` | — | Cliente comercial ≠ usuario de plataforma |
| `carts` | ✔ | carrito | `CartsApi` | `catalog`, `inventory`, `customers`, `stores` | No guarda precios; se bloquea mientras hay un pago en curso |
| `orders` | ✔ | pedido, líneas, historial | `OrdersApi` | — | Máquina de estados; valores históricos congelados |
| `payments` | ✔ (sandbox y Nuvei) | pagos, cuenta de Nuvei por comercio | `PaymentsApi` | puerto `PaymentGateway` | Nunca datos de tarjeta |
| `shipping` | ✔ (registro) | envíos, tarifas, zonas | `ShippingApi` | puerto `ShippingProvider` | |
| `tax` | ✘ | jurisdicciones, tasas, snapshots | `TaxApi` | puerto `TaxProvider` | País-agnóstico; Ecuador como mercado de validación |
| `saga` (checkout) | ✔ | estado de saga, log de pasos | `CheckoutUseCases` | `inventory`, `orders`, `payments`, `shipping` (+`pricing`, `tax`) | Único orquestador |
| `outbox` | ✔ | eventos pendientes | `OutboxApi.publish` | adaptadores de salida | |
| `entitlements` | ✔ | caché de límites | `EntitlementsGate` | Management | Management es la autoridad |
| `storefront` | ✔ | claves de tienda | `StoreKeyDirectory` | — | Evoluciona a *store* (tienda) |
| `audit` | ✘ | auditoría administrativa | `AuditApi` | — | Quién, qué, tenant, tienda, resultado |
| `returns` | ✘ | devoluciones | `ReturnsApi` | `orders`, `payments`, `inventory` | Autorización ≠ ejecución del reembolso |

## Reglas de dependencia (permitidas)
`saga → {inventory, orders, payments, shipping, carts, customers, pricing, tax}` · `carts → {catalog, inventory, customers, stores}` · `orders → customers` (sesión del comprador) · `returns → {orders, payments, inventory}` · todos → `shared` (errores, dinero) y `entitlements`. **Prohibido**: ciclos, acceso a tablas ajenas, controladores con reglas de negocio, entidades de BD expuestas por la API.

## Qué no pertenece a Commerce
Contenido y presentación (StuvGraph) · identidad, planes, cobro de la suscripción, entitlements (Management) · paneles visuales (futuro, fuera de este repositorio).
