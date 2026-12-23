# API REST (v1)

Base: `https://<host>`. Dos familias, dos esquemas de autenticación. Formato JSON UTF-8. Los DTO no exponen entidades de BD.

## Tienda — `/store/v1` (clave de tienda)
Cabecera `X-Store-Key: sck_…` (una por tienda/organización; se crea en el panel y se muestra una vez). CORS: solo los orígenes de `CORS_ALLOWED_ORIGINS`; métodos `GET, POST, PUT, PATCH, DELETE, OPTIONS`. Lo propio de un comprador exige además `X-Customer-Token: scs_…` (se obtiene al registrarse o iniciar sesión; 30 días). Un token inválido responde `401`, nunca se trata como invitado.

| Método y ruta | Descripción |
|---|---|
| `GET /store/v1/store` | Configuración pública de la tienda de la clave (código, nombre, moneda, idioma, zona horaria). `404` si la clave es de organización o la tienda está desactivada |
| `GET /store/v1/products` | Productos a la venta. `query` (nombre, marca o SKU, sin distinguir tildes), `category` (slug; incluye subcategorías), `sort` (`NEWEST`, `NAME`, `PRICE_ASC`, `PRICE_DESC`), `page`, `limit` (máx. 100). Con `ids` devuelve esos productos en ese orden (máx. 50) |
| `GET /store/v1/products/{slug}` | Ficha con opciones, variantes, fotos y unidades disponibles (como mucho informa 10) |
| `GET /store/v1/categories` | Todas las categorías; el árbol se arma con `parentId` |
| `POST /store/v1/checkouts` | Inicia un checkout (**cabecera `Idempotency-Key` obligatoria**) |
| `GET /store/v1/checkouts/{id}` | Estado del checkout |
| `POST /store/v1/carts` `{ "currency"? }` | Abre un carrito (con sesión devuelve el que ya tenga abierto). La moneda es opcional si la clave es de una tienda |
| `GET /store/v1/carts/{id}` | Carrito con precios y disponibilidad vigentes; `issue` por línea y `readyForCheckout` |
| `PUT /store/v1/carts/{id}/items/{sku}` `{ "quantity": n }` · `DELETE …/{sku}` | **Fija** la cantidad (0 = quitar). Idempotente |
| `POST /store/v1/carts/{id}/claim` | Tras iniciar sesión: pasa el carrito anónimo al comprador o lo suma al que tenía |
| `POST /store/v1/carts/{id}/quote` `{ "country"?, "city"?, "shippingRateId"?, "discountCode"?, "customerEmail"? }` | Total con envío y descuento, formas de envío posibles y, si el código no vale, el motivo en `discountIssue`. No reserva ni gasta nada |
| `POST /store/v1/carts/{id}/checkout` | Paga el carrito (**`Idempotency-Key` obligatoria**) |
| `GET /store/v1/payment-config` | Pasarela y claves públicas para tokenizar la tarjeta. `404` si la tienda aún no puede cobrar |
| `POST /store/v1/customers` · `POST`/`DELETE /store/v1/customers/sessions` | Registro, inicio y cierre de sesión. 5 contraseñas erróneas bloquean la cuenta 15 min |
| `GET`/`PATCH /store/v1/customers/me` · `/me/addresses` (`GET`, `POST`, `PUT /{id}`, `DELETE /{id}`) · `GET /me/orders` | Cuenta, direcciones y pedidos hechos con sesión |

Cuerpo de `POST /checkouts`:
```json
{ "customerEmail": "ana@example.com", "currency": "USD",
  "lines": [ { "sku": "TSHIRT-M", "quantity": 2 } ],
  "address": { "recipient": "Ana Pérez", "line1": "Av. Principal 123", "city": "Quito", "postalCode": "170150", "country": "EC" },
  "paymentToken": "<token opaco de la pasarela>" }
```
Cuerpo de `POST /carts/{id}/checkout`: `customerEmail` (solo invitados), `address` **o** `savedAddressId` (con sesión), `paymentToken` (se omite si el total es 0), `shippingRateId` (obligatorio si la tienda tiene tarifas de envío), `discountCode` y `expectedTotalCents` (el `totalCents` de la cotización). `POST /checkouts` admite también `shippingRateId` y `discountCode`. Si el precio cambió responde `409 price_changed` y no cobra. Mientras hay un pago en curso el carrito no se edita ni admite otro (`409`); si falla, vuelve a quedar abierto.

Respuestas de ambos: `201` completado · `202` en curso o en revisión (consultar el `GET`) · `422` falló y se revirtió · `401` clave inválida · `400` validación · `429/503` límites. Estados visibles: `PROCESSING`, `ROLLING_BACK`, `COMPLETED`, `FAILED`, `UNDER_REVIEW`. Repetir la misma `Idempotency-Key` devuelve la misma saga; nunca duplica pedido ni cobro.

## Panel — `/api/v1/admin` (JWT de cliente de Management)
`Authorization: Bearer <token>` (RS256, issuer `TENANT_JWT_ISSUER`, claims `org_id` y `role`). Lectura: cualquier miembro. **Escritura: solo `OWNER`.**

| Recurso | Rutas |
|---|---|
| Productos | `GET /products?query=&status=&categoryId=&page=&limit=` · `GET /products/{id}` · `POST /products` · `PUT /products/{id}` (ficha completa; las variantes se reconocen por su SKU) · `PATCH /products/{id}` `{ "status": "DRAFT\|ACTIVE\|ARCHIVED" }`. Los archivados no cuentan para el límite del plan |
| Categorías | `GET`/`POST /categories` · `PUT`/`DELETE /categories/{id}` (hasta 5 niveles) |
| Tarifas de envío | `GET`/`POST /shipping-rates` · `PUT /shipping-rates/{id}`. Por país y, dentro de un país, por ciudad; `freeFromCents`: gratis desde ese importe. Con una tarifa activa, pagar exige elegir envío |
| Descuentos | `GET`/`POST /discounts` · `PUT /discounts/{id}`. `PERCENT`, `FIXED` o `FREE_SHIPPING`, con mínimo de compra, fechas, límite de usos y un uso por cliente |
| Stock | `GET /stock/{sku}` · `PUT /stock/{sku}` `{ "onHand": n }` |
| Clientes | `GET /customers?query=` (paginado) · `GET /customers/{id}` · `PATCH /customers/{id}` · `DELETE /customers/{id}` (suprime los datos personales; no se puede deshacer; los pedidos se conservan) |
| Pagos | `GET /payments?status=` (paginado; `PENDING` y `REVIEW` necesitan atención) · `POST /payments/{id}/resolve` `{ "transactionId"? }` · `GET`/`PUT /payments/nuvei` (solo `OWNER`; la `appKey` nunca se devuelve) |
| Pedidos | `GET /orders?email=` (paginado) · `GET /orders/{id}` · `PUT /orders/{id}/shipment` `{ "delivered", "carrier", "tracking", "trackingUrl" }` · `POST /orders/{id}/refund` `{ "restock" }` (devuelve todo el importe; `409` si la pasarela no lo confirma, y se puede repetir) |
| Tiendas | `GET /stores` · `GET /stores/{id}` · `POST /stores` `{ "code", "name", "defaultCurrency", "defaultLocale", "timezone" }` · `PATCH /stores/{id}` (cualquier subconjunto de `name`, `defaultCurrency`, `defaultLocale`, `timezone`, `active`; el `code` es inmutable). `402` si el plan no permite más tiendas (`ecommerce.stores.max`, por defecto 1) · `409` código repetido |
| Factura electrónica | `GET`/`PUT /invoicing` `{ "enabled", "emissionPointId", "vatPercent" }` (`available: false`: el servidor no está conectado con Facturación) · `GET /invoicing/emission-points` · `GET /invoicing/orders/{id}` (`PENDING`, `SENT`, `AUTHORIZED`, `REJECTED`, `CANCELLED`; `creditNoteNeeded`) · `POST /invoicing/orders/{id}/retry`. Guardar y reintentar, solo `OWNER`. En la tienda, la cotización devuelve `invoiceOffered` y `billingRequired`, y el pago acepta `billing` `{ "idType": "RUC\|CEDULA\|PASSPORT\|FOREIGN_ID", "idNumber", "name", "address"? }` |
| Correos | `GET`/`PUT /mail-settings` `{ "contactEmail", "senderName", "customerEmails", "merchantEmails" }`. La respuesta añade `available`: `false` si el servidor no tiene proveedor de correo |
| Claves de tienda | `GET /store-keys` · `POST /store-keys` `{ "label": "…", "storeId": "<opcional>" }` · `DELETE /store-keys/{id}`. Con `storeId` la clave solo da acceso a esa tienda y deja de funcionar si la tienda se desactiva |
| Observabilidad (solo `OWNER`) | `GET /observability/overview?period=` (`24h`, `7d` por defecto, `30d`): compras completadas, fallidas y su motivo, tiempo hasta confirmar, pagos y rechazos, avisos de Nuvei, uso de la API y lo que necesita atención · `GET /observability/requests?period=&status=&before=&limit=` (`status`: un código o una clase como `5xx`) |
| Checkouts atascados | `GET /checkouts/stuck` · `GET /checkouts/{id}/history` · `POST /checkouts/{id}/resume` |

## Cobro con Nuvei
Ver [ADR-009](../decisions/ADR-009-cobro-por-comercio.md). El comercio guarda su cuenta en `PUT /api/v1/admin/payments/nuvei` y registra en Nuvei la URL de avisos `https://<host>/webhooks/nuvei/{organizationId}` (`webhookPath` en la respuesta). El navegador tokeniza con el SDK de Paymentez usando **el correo del comprador como `user.id`** (el mismo que se envía al pagar; con otro, Nuvei rechaza el token).

Códigos del aviso (los define Paymentez): `200` recibido · `203` firma inválida · `409` reintentar más tarde. Nunca `5xx`: cancelaría sus reintentos.

## Errores
Hoy: `{ "code": "...", "message": "..." }` con códigos HTTP coherentes (400/401/403/404/409/422). **Objetivo (Fase 2)**: RFC 9457 `application/problem+json` conservando `code`, más `traceId`. Cualquier cambio será aditivo.

Toda respuesta a una petición identificada (clave de tienda o token válidos) lleva `X-Request-Id`, con el que se encuentra en el registro de peticiones. El registro guarda método, patrón de la ruta, código, duración, código de error y `User-Agent`; nunca cuerpos, IP ni la ruta real. Se borra a los 60 días (`OBSERVABILITY_RETENTION`, duración ISO-8601).

## Operación
`GET /actuator/health` (liveness/readiness en `/health/liveness|readiness`) · `GET /actuator/prometheus` (basic auth, rol `METRICS`) · OpenAPI/Swagger **solo** con `API_DOCS_ENABLED=true` (nunca en producción): `GET /v3/api-docs`, `/swagger-ui.html`.

## Contrato OpenAPI versionado
`docs/api/openapi.json` es el contrato generado del código real por la prueba de integración `StuvcommerceApplicationTests` (se exporta en `build/openapi/stuvcommerce.json`; si cambia una ruta, actualizar este archivo en el mismo PR). La prueba falla si desaparece una ruta pública conocida.

## Contratos pendientes
Paginación por cursor uniforme, filtros y ordenación, `If-Match`/`version` en ediciones, anotaciones OpenAPI (descripciones y ejemplos), webhooks salientes por organización, límite de tasa documentado por clave. No habrá GraphQL hasta que REST sea estable (ADR-007).
