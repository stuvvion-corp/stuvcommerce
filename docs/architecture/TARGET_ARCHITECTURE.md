# Arquitectura objetivo

## Decisiones de base (ver `decisions/`)
- **Monolito modular + hexagonal + DDD** (ADR-002). Un solo despliegue; cada contexto con sus tablas y su paquete `api`; extracción a servicio posible sustituyendo `api` por un cliente remoto.
- **WebFlux + corrutinas + R2DBC** se mantiene (ADR-001): el repositorio ya lo usa, el trabajo es I/O (BD, Management, pasarelas) y no hay JPA que mezclar. Regla: nada bloqueante en hilos de Netty; Flyway usa JDBC únicamente al arrancar.
- **Stack**: Kotlin, Spring Boot, PostgreSQL 17, Flyway, Micrometer + OpenTelemetry, springdoc.
- **Estilo de integración**: APIs REST estables · eventos por **outbox transaccional** · **saga orquestada** para flujos que cruzan sistemas.

## Vista de contenedores
```
Clientes: sitios/apps (X-Store-Key) · panel (JWT de cliente) · Management (servicio) · pasarelas (webhooks firmados)
   │
Caddy/Gateway (TLS, rate limit, límites de tamaño)
   │
StuvCommerce  [ web adapters ] → [ application services + puertos ] → [ domain ]
   │                                   │
   │                                   ├─ R2DBC → PostgreSQL (org_id en todo; RLS)
   │                                   ├─ outbox → relé → Management /usage, webhooks de tenant
   │                                   └─ adaptadores salientes: PaymentGateway, ShippingProvider, TaxProvider, StuvGraph
   └─ /actuator (health, prometheus), OTel → Tempo/Loki
```

## Módulos objetivo (resumen; detalle en MODULE_BOUNDARIES.md)
Plataforma y tenancy · Organización y tienda · Catálogo · Precios y promociones · Inventario · Clientes y cuentas B2B · Carrito · Checkout (saga) · Pedidos · Pagos · Envíos · Impuestos · Devoluciones · Eventos/webhooks · Auditoría · Extensiones (plugins, fase 5).

## Estilos de transacción
| Caso | Mecanismo |
|---|---|
| Operación local (reservar stock, crear pedido) | Transacción PostgreSQL corta; nunca abierta durante llamadas a terceros |
| Flujo multi-sistema (checkout) | Saga orquestada con estado durable, compensaciones, reintentos con backoff e intervención manual |
| Publicar eventos | Outbox en la misma transacción que el cambio de estado; relé con `FOR UPDATE SKIP LOCKED`; consumo idempotente por `eventId` |
| Pagos | Pasarela idempotente por clave = id de saga; confirmación **solo** por respuesta de proveedor o webhook firmado |

## Contratos de API
`/store/v1/**` (público con clave de tienda) y `/api/v1/admin/**` (JWT). Versionado en ruta; cambios incompatibles = `/v2`. Errores RFC 9457. Paginación por cursor (`limit`, `cursor`, `nextCursor`). `Idempotency-Key` obligatoria en operaciones que crean pedidos/cobros. Concurrencia optimista con `version`/`If-Match` donde haya edición concurrente. OpenAPI generado y probado.

## Extensibilidad
Puertos para: `PaymentGateway`, `ShippingProvider`, `TaxProvider`, `NotificationSender`, `SearchProvider`, `ErpConnector`, `ObjectStorage`. Implementaciones internas de confianza en el mismo proceso; **ningún código de terceros se ejecuta dentro del núcleo** (los plugins de terceros, si llegan, serán servicios externos con manifiesto, permisos y webhooks, nunca carga dinámica de código).

## Despliegue
Imagen única, configuración 100 % por variables de entorno, secretos externos, mismos artefactos para SaaS y despliegue privado (licencia/entitlements validados por el mismo contrato con Management o un equivalente local).

## Observabilidad
Logs JSON con `traceId`/`requestId`/`orgId`; métricas Micrometer (latencia, errores, checkouts por estado, conflictos de reserva, backlog de outbox, sagas en intervención); trazas OTel; health liveness/readiness separados.
