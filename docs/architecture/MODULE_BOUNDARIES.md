# Fronteras de módulos

Regla única: **un módulo solo conoce el paquete `api` de otro**. ArchUnit lo hace cumplir (`ArchitectureTest`). Cada módulo es dueño de sus tablas (prefijo `<modulo>_`). El dominio no depende de Spring ni de R2DBC.

| Módulo | Hoy | Dueño de | Expone (`api`) | Consume | Notas |
|---|---|---|---|---|---|
| `catalog` | ✔ | producto, variantes, categorías | `CatalogApi` (precio y datos de venta por SKU) | `entitlements`, `inventory` | Guarda en S3 las fotos que suben los comercios (`commerce/{organización}/`, bucket privado, `GET /media/{organización}/{archivo}` la entrega desde el bucket); también acepta direcciones https externas |
| `promotions` | ✔ | códigos de descuento y sus usos | `PromotionsApi` | — | Un uso por compra; se devuelve si la compra falla |
| `giftcards` | ✔ | tarjetas regalo y sus movimientos | `GiftCardsApi` (saldo, canje, devolución) | — | Del código solo se guarda el SHA-256 |
| `pricing` | ✘ | listas de precio | `PricingApi` | `catalog` | El cliente nunca envía precios |
| `inventory` | ✔ | stock, reservas, (futuro: almacenes, movimientos) | `InventoryApi` (reservar/liberar/confirmar) | — | Reserva atómica; `CHECK` en BD |
| `customers` | ✔ | clientes, direcciones, sesiones, condiciones de empresa y cargos a crédito | `CustomersApi`, `TradeApi` | — | Cliente comercial ≠ usuario de plataforma |
| `carts` | ✔ | carrito | `CartsApi` | `catalog`, `inventory`, `customers`, `stores`, `notifications` | No guarda precios; se bloquea mientras hay un pago en curso |
| `orders` | ✔ | pedido, líneas | `OrdersApi` | `shipping`, `payments`, `inventory` (guía y reembolso) | Máquina de estados; valores históricos congelados |
| `payments` | ✔ (sandbox y Nuvei) | pagos, cuenta de Nuvei por comercio | `PaymentsApi` | puerto `PaymentGateway` | Nunca datos de tarjeta |
| `notifications` | ✔ | correos (pedidos, contraseña, carrito) y sus ajustes | `NotificationsApi` | `stores`, puerto `MailSender` | Cola propia; el correo se encola en la transacción del pedido |
| `invoicing` | ✔ | ajustes, datos fiscales del comprador y estado de cada factura | `InvoicingApi` | puerto `InvoiceIssuer` (servicio de facturación) | La factura se anota en la transacción del pedido |
| `shipping` | ✔ | envíos y tarifas | `ShippingApi` | puerto `ShippingProvider` | |
| `tax` | ✘ | jurisdicciones, tasas, snapshots | `TaxApi` | puerto `TaxProvider` | País-agnóstico; Ecuador como mercado de validación |
| `saga` (checkout) | ✔ | estado de saga, log de pasos | `CheckoutUseCases` | `inventory`, `orders`, `payments`, `shipping` (+`pricing`, `tax`) | Único orquestador |
| `outbox` | ✔ | eventos pendientes | `OutboxApi.publish` | adaptadores de salida | |
| `entitlements` | ✔ | caché de límites | `EntitlementsGate` | Management | Management es la autoridad |
| `storefront` | ✔ | claves de tienda | `StoreKeyDirectory` | — | Evoluciona a *store* (tienda) |
| `audit` | ✘ | auditoría administrativa | `AuditApi` | — | Quién, qué, tenant, tienda, resultado |
| `returns` | ✘ | devoluciones | `ReturnsApi` | `orders`, `payments`, `inventory` | Autorización ≠ ejecución del reembolso |

## Reglas de dependencia (permitidas)
`saga → {inventory, orders, payments, shipping, carts, customers, catalog, promotions, giftcards, pricing, tax}` · `carts → {catalog, inventory, customers, stores, notifications}` · `customers → notifications` · `orders → {customers, shipping, payments, inventory, notifications, invoicing, giftcards}` · `saga → invoicing` · `notifications → stores` · `catalog → inventory` · `returns → {orders, payments, inventory}` · todos → `shared` (errores, dinero) y `entitlements`. **Prohibido**: ciclos, acceso a tablas ajenas, controladores con reglas de negocio, entidades de BD expuestas por la API.

## Qué no pertenece a Commerce
Contenido y presentación (StuvGraph) · identidad, planes, cobro de la suscripción, entitlements (Management) · paneles visuales (futuro, fuera de este repositorio).
