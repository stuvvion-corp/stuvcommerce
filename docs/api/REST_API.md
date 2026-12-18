# API REST (v1)

Base: `https://<host>`. Dos familias, dos esquemas de autenticación. Formato JSON UTF-8. Los DTO no exponen entidades de BD.

## Tienda — `/store/v1` (clave de tienda)
Cabecera `X-Store-Key: sck_…` (una por tienda/organización; se crea en el panel y se muestra una vez). CORS: solo los orígenes de `CORS_ALLOWED_ORIGINS`; métodos `GET, POST, OPTIONS`.

| Método y ruta | Descripción |
|---|---|
| `GET /store/v1/store` | Configuración pública de la tienda de la clave (código, nombre, moneda, idioma, zona horaria). `404` si la clave es de organización o la tienda está desactivada |
| `GET /store/v1/products` | Productos activos de la organización |
| `POST /store/v1/checkouts` | Inicia un checkout (**cabecera `Idempotency-Key` obligatoria**) |
| `GET /store/v1/checkouts/{id}` | Estado del checkout |

Cuerpo de `POST /checkouts`:
```json
{ "customerEmail": "ana@example.com", "currency": "USD",
  "lines": [ { "sku": "TSHIRT-M", "quantity": 2 } ],
  "address": { "recipient": "Ana Pérez", "line1": "Av. Principal 123", "city": "Quito", "postalCode": "170150", "country": "EC" },
  "paymentToken": "<token opaco de la pasarela>" }
```
Respuestas: `201` completado · `202` en curso o en revisión (consultar el `GET`) · `422` falló y se revirtió · `401` clave inválida · `400` validación · `429/503` límites. Estados visibles: `PROCESSING`, `ROLLING_BACK`, `COMPLETED`, `FAILED`, `UNDER_REVIEW`. Repetir la misma `Idempotency-Key` devuelve la misma saga; nunca duplica pedido ni cobro.

## Panel — `/api/v1/admin` (JWT de cliente de Management)
`Authorization: Bearer <token>` (RS256, issuer `TENANT_JWT_ISSUER`, claims `org_id` y `role`). Lectura: cualquier miembro. **Escritura: solo `OWNER`.**

| Recurso | Rutas |
|---|---|
| Productos | `GET /products` · `GET /products/{sku}` · `POST /products` · `PATCH /products/{sku}` |
| Stock | `GET /stock/{sku}` · `PUT /stock/{sku}` `{ "onHand": n }` |
| Pedidos | `GET /orders` (paginado) · `GET /orders/{id}` |
| Tiendas | `GET /stores` · `GET /stores/{id}` · `POST /stores` `{ "code", "name", "defaultCurrency", "defaultLocale", "timezone" }` · `PATCH /stores/{id}` (cualquier subconjunto de `name`, `defaultCurrency`, `defaultLocale`, `timezone`, `active`; el `code` es inmutable). `402` si el plan no permite más tiendas (`ecommerce.stores.max`, por defecto 1) · `409` código repetido |
| Claves de tienda | `GET /store-keys` · `POST /store-keys` `{ "label": "…", "storeId": "<opcional>" }` · `DELETE /store-keys/{id}`. Con `storeId` la clave solo da acceso a esa tienda y deja de funcionar si la tienda se desactiva |
| Checkouts atascados | `GET /checkouts/stuck` · `GET /checkouts/{id}/history` · `POST /checkouts/{id}/resume` |

## Errores
Hoy: `{ "code": "...", "message": "..." }` con códigos HTTP coherentes (400/401/403/404/409/422). **Objetivo (Fase 2)**: RFC 9457 `application/problem+json` conservando `code`, más `traceId`. Cualquier cambio será aditivo.

## Operación
`GET /actuator/health` (liveness/readiness en `/health/liveness|readiness`) · `GET /actuator/prometheus` (basic auth, rol `METRICS`) · OpenAPI/Swagger **solo** con `API_DOCS_ENABLED=true` (nunca en producción): `GET /v3/api-docs`, `/swagger-ui.html`.

## Contrato OpenAPI versionado
`docs/api/openapi.json` es el contrato generado del código real por la prueba de integración `StuvcommerceApplicationTests` (se exporta en `build/openapi/stuvcommerce.json`; si cambia una ruta, actualizar este archivo en el mismo PR). La prueba falla si desaparece una ruta pública conocida.

## Contratos pendientes
Paginación por cursor uniforme, filtros y ordenación, `If-Match`/`version` en ediciones, anotaciones OpenAPI (descripciones y ejemplos), webhooks salientes por organización, límite de tasa documentado por clave. No habrá GraphQL hasta que REST sea estable (ADR-007).
