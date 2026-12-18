# Multitenancy

## Modelo
| Concepto | Dueño | Notas |
|---|---|---|
| **Tenant / organización** | Management (`org_id` UUID) | Viene firmado en el JWT del cliente (`org_id`) y en la clave de tienda resuelta |
| **Tienda** | Commerce (`stores`, `store_store`) | Una organización tiene N tiendas (límite `ecommerce.stores.max`; por defecto 1). Cada una con código único por organización, moneda, idioma y zona horaria. Las claves de tienda pueden vincularse a una tienda. **Pendiente**: que catálogo, precios, stock y pedidos lleven `store_id` (publicación por tienda) |
| **Usuario del panel** | Management (cuenta de cliente `OWNER`/`MEMBER`) | Commerce no guarda usuarios |
| **Comprador** | Commerce (cliente comercial, futuro) | Nunca se confunde con un usuario de plataforma |
| **Cuenta de servicio** | Management (`client_credentials`) | Management↔Commerce |

## Reglas
1. El tenant **nunca** viene del cliente: se deduce del JWT validado (JWKS de Management, issuer fijo, `org_id` UUID obligatorio) o de la clave `sck_…` (hash SHA-256 → organización).
2. Toda tabla tiene `org_id NOT NULL`; toda consulta lo filtra; las claves únicas incluyen `org_id` (`UNIQUE (org_id, sku)`, `UNIQUE (org_id, ref)`).
3. Trabajos en segundo plano (saga, outbox) llevan `org_id` explícito en su estado; ningún job lee «el tenant actual» de un contexto implícito.
4. Eventos: incluyen `org_id`, `aggregate_id`, `type`, `id` (clave de idempotencia).
5. Cachés: clave con prefijo `org:{id}:`. Logs: `orgId` como campo, sin datos personales.
6. El tenant del token **no** concede permisos por sí solo: escritura exige rol `OWNER`; lectura, cualquier miembro.

## Estado de verificación
| Control | Estado |
|---|---|
| Filtro `org_id` en repositorios | Presente por lectura; pruebas de aislamiento entre dos tenants contra PostgreSQL real **solo en tiendas** (`StoresIT`) e inventario por organización (`InventoryIT`); faltan catálogo, pedidos y claves |
| Restricciones únicas por `org_id` | ✔ en `V1` |
| RLS PostgreSQL | **No implementado** |
| Caché de entitlements por organización | ✔ (clave = org) |

## Plan de endurecimiento (Fase 2)
1. **Pruebas de aislamiento** por contexto (REST y saga/outbox): dos organizaciones, mismo SKU, nunca se ven ni se mezclan reservas, pedidos ni claves de tienda.
2. **RLS como defensa adicional** (no sustituye la autorización de la aplicación): `ALTER TABLE … ENABLE ROW LEVEL SECURITY` + política `org_id = current_setting('app.org_id')::uuid`; la aplicación fija `SET LOCAL app.org_id` al inicio de cada transacción (rol de aplicación sin `BYPASSRLS`; el migrador sí). Requiere un `TransactionRunner` que lo haga de forma uniforme.
3. ~~Introducir tiendas y claves por tienda~~ (hecho en V2). Siguiente: `store_id` en publicaciones de catálogo, precios y pedidos; aplicar `ecommerce.storefront_keys.max`.
4. Evaluar esquema/BD dedicada por organización solo para despliegues Enterprise (la frontera por contextos ya lo permite).
