# Auditoría del repositorio — Fase 0 y Fase 1

Fecha: 2026-11-30 · Alcance: lectura del repositorio entregado (solo lectura; el único cambio hecho durante la auditoría es el nombre del JAR en el `Dockerfile`, ver R-01). **Nada se compiló ni ejecutó**: el entorno de auditoría no tiene Gradle, Docker ni acceso a Maven. Todo lo que sigue es *lectura estática*.

## 1. Inventario
| Elemento | Detalle |
|---|---|
| Lenguaje / framework | Kotlin 2.3, Spring Boot 4 (WebFlux), corrutinas, Gradle (catálogo `gradle/libs.versions.toml`) |
| Persistencia | PostgreSQL vía **R2DBC**; Flyway con JDBC solo al arrancar; migración única `V1__commerce_schema.sql` (12 tablas) |
| Código | 92 archivos Kotlin en `src/main`, 9 contextos; 8 clases de test (unitarias, ArchUnit, 1 integración con Testcontainers) |
| Seguridad | Spring Security: 4 cadenas (métricas con basic, `/store/**` con clave de tienda, `/api/**` con JWT de Management, resto denegado salvo health) |
| Operación | `Dockerfile` multi-etapa (usuario no root, tini, healthcheck), `.env.example` (solo nombres), semilla de desarrollo |
| Ausente | CI, OpenAPI exportado, tests de contrato, migraciones adicionales, GraphQL, panel, `docker-compose` |

## 2. Arquitectura actual
**Hexagonal por contexto** con ArchUnit (`ArchitectureTest`): `domain` puro (sin Spring/R2DBC), `application` (puertos in/out + servicios), `adapter` (web, persistencia R2DBC, gateways). Los contextos solo se hablan por su paquete `api`.
| Contexto | Responsabilidad actual | Tablas |
|---|---|---|
| `catalog` | Producto plano por SKU: nombre, precio en céntimos, moneda, activo. Límite por plan | `catalog_product` |
| `inventory` | Stock `on_hand/reserved` con `CHECK (reserved <= on_hand)`; reservas idempotentes por `ref` | `inventory_stock`, `inventory_reservation` |
| `orders` | Pedido con líneas y precios congelados; estados `PENDING/CONFIRMED/CANCELLED` | `orders_order`, `orders_line` |
| `payments` | Puerto `PaymentGateway` + **simulador**; idempotencia; reembolso | `payments_payment` |
| `shipping` | Registro interno de envío y tracking | `shipping_shipment` |
| `saga` | Checkout orquestado de 5 pasos, compensaciones, reintentos con backoff, intervención manual, recuperación | `saga_instance`, `saga_line`, `saga_step_log` |
| `outbox` | Outbox transaccional + relé + reporte de uso a Management | `outbox_event` |
| `entitlements` | Límites del plan desde Management (caché 2 min, gracia 15 min, *fail-closed*) | — |
| `storefront` | Claves de tienda `sck_…` (hash SHA-256) | `storefront_key` |
Multi-tenancy: **todas las tablas llevan `org_id`** (organización de Management) y las consultas lo filtran; sin RLS. Una clave de tienda = una organización (no existe la entidad *tienda*).

## 3. Capacidades de dominio: existe / parcial / falta
| Capacidad (prompt §6) | Estado | Nota |
|---|---|---|
| Tenancy por organización | **Parcial** | `org_id` en todo; sin RLS ni pruebas de aislamiento entre tenants |
| Organizaciones y tiendas | **Falta** (tienda) | No existe `store`; 1 org = 1 conjunto de datos |
| Catálogo | **Parcial** | Producto plano; sin variantes, atributos, categorías, colecciones, marcas, medios, bundles, ciclo de vida |
| Precios y promociones | **Falta** | Un precio por producto; sin listas, descuentos ni cupones |
| Inventario | **Existe (núcleo)** | Reserva atómica y anti-sobreventa; falta almacenes, ajustes con movimientos, expiración de reservas, backorders |
| Clientes y cuentas B2B | **Falta** | Solo `customer_email` en el pedido |
| Carrito | **Falta** | Checkout directo con líneas |
| Checkout | **Existe (núcleo)** | Saga idempotente con `Idempotency-Key`; sin impuestos/envío calculados |
| Pedidos | **Parcial** | 3 estados; sin historial de estados, ajustes, devoluciones |
| Pagos | **Parcial** | Puerto + simulador; **sin pasarela real ni webhooks de confirmación** |
| Envíos | **Parcial** | Registro interno; sin zonas/tarifas/proveedores |
| Impuestos | **Falta** | — |
| Devoluciones/reembolsos | **Parcial** | Reembolso como compensación de saga; sin flujo de devolución |
| Eventos y webhooks | **Parcial** | Outbox + 3 eventos de checkout; sin webhooks salientes por tenant |
| Auditoría | **Parcial** | `saga_step_log` (solo inserciones); sin auditoría general de acciones de administración |
| Observabilidad | **Parcial** | Actuator + Prometheus; sin trazas OTel, sin métricas de negocio, correlación de peticiones no verificada |
| API | **Parcial** | REST sin paginación uniforme documentada, errores `{code,message}` (no RFC 9457), OpenAPI solo bajo flag |
| GraphQL | **No planificado** | Decisión: no hasta que REST esté estable (ADR-007) |

## 4. Riesgos críticos
| ID | Sev. | Riesgo | Evidencia | Acción |
|---|---|---|---|---|
| R-00 | **Alta** | Código **nunca compilado ni probado** | README «Estado honesto» | `./gradlew clean test integrationTest` en CI antes de cualquier otra cosa |
| R-01 | Alta (**corregido**) | `Dockerfile` extraía `build/libs/commerce.jar` pero `bootJar` genera `stuvcommerce.jar`: la imagen no se construía | `Dockerfile:14` vs `build.gradle.kts:72` | Corregido a `stuvcommerce.jar` (sin construir aún) |
| R-02 | Alta | Pagos solo simulados; con cualquier otro valor la app no arranca (diseño seguro, pero no vendible) | `payments/adapter/output/gateway` | Adaptador real idempotente + webhooks firmados (Fase 4) |
| R-03 | Alta | Aislamiento por tenant solo por convención (`org_id` en consultas); un olvido filtra datos entre clientes | Repositorios R2DBC | Pruebas de aislamiento por contexto + RLS como defensa adicional (TENANCY.md) |
| R-04 | Media | Sin límite de tasa por clave de tienda; `api.requests.*` no se mide | README | Rate limit en el borde (Caddy/gateway) y en la app |
| R-05 | Media | `Idempotency-Key` repetida con **cuerpo distinto** no se detecta (gana el primero) | `docs/domain/CHECKOUT_SAGA.md` | Guardar hash del cuerpo y responder 422/409 |
| R-06 | Media | Dos modelos de moneda: una por pedido; sin multimoneda | `orders_order.currency` | Decidir en Fase 3 (precios por moneda) |
| R-07 | Media | Sin CI, sin escaneo de secretos ni de dependencias | repo | Pipeline GitHub Actions (ver `testing/TESTING.md`) |
| R-08 | Media | Si Management cae pasada la gracia (15 min) el checkout se deniega (*fail-closed*) | `CachedEntitlementsGate` | Decisión D-C1: política por límite (ADR-005) |
| R-09 | Baja | Token de pago se borra tras el cobro, pero vive en BD durante la saga | saga | Aceptable (token opaco); documentado |
| R-10 | Baja | Un solo `V1`: toda corrección futura exige migraciones nuevas (no editar V1 una vez aplicada) | Flyway | Regla en `decisions/ADR-006` |

## 5. Qué conservar sin cambios
Hexagonal + ArchUnit; saga orquestada con estado durable; reserva atómica con `CHECK` en BD; outbox transaccional; precios en céntimos enteros; claves de tienda con hash; separación migrador/aplicación; *fail-closed* ante dudas de seguridad; identidad delegada a Management.

## 6. Qué refactorizar (antes de añadir funciones)
1. Errores a **RFC 9457** (`application/problem+json`) manteniendo `code`.
2. Introducir `store_id` (tienda) en el modelo y en las claves de tienda; mantener `org_id` como tenant.
3. Historial de estados del pedido y máquina de estados explícita en `domain`.
4. Auditoría de acciones administrativas (tabla propia `audit_event`).
5. Correlación (`X-Request-Id`) y trazas OTel.

## 7. Propuesta
Arquitectura objetivo: `architecture/TARGET_ARCHITECTURE.md` · fronteras de módulos: `architecture/MODULE_BOUNDARIES.md` · tenancy: `architecture/TENANCY.md` · secuencia y criterios de aceptación: `roadmap/ROADMAP.md`. **Parada tras la Fase 1:** no se implementa nada de la Fase 2 en adelante sin aprobación.
