# Auditoría de brechas: StuvCommerce frente al Documento Maestro v1.0

**Fecha:** 18-12-2026 · **Rama base:** `main` @ `ab9b8ec` · **Alcance:** repositorio `stuvcommerce` (backend) y su relación con `management`, `manager` y `stuvvion-infra`.
**Método:** lectura del código, migraciones y documentación; compilación y ejecución real de las pruebas (JDK 21, Gradle 9.9.2, PostgreSQL 16 local). No se contrastó AWS ni el servicio desplegado (**NO VERIFICADO** en producción).

> Línea base: no existe auditoría previa de StuvCommerce contra este documento; esta es la primera. Las novedades futuras se medirán contra este archivo.

## A. Resumen ejecutivo

- El repositorio tiene un **núcleo transaccional sólido pero estrecho**: catálogo por SKU, stock con reserva atómica, pedido con precios congelados, pago simulado, envío y una saga de checkout con compensaciones, outbox y reporte de uso a Management. Arquitectura hexagonal por contextos con pruebas de arquitectura (ArchUnit).
- Frente al Documento Maestro, la **Fase 1 (Commerce Core) está aproximadamente al 25 %**: faltan variantes, categorías, listas de precios, clientes, carrito, impuestos, envíos con tarifas, una pasarela real y el panel administrativo.
- **Verificado por primera vez**: el proyecto compila y sus pruebas pasan. Antes de este trabajo las pruebas de integración nunca se habían ejecutado (requerían Docker). Ahora: 44 unitarias + 11 de integración en verde contra PostgreSQL real, incluido el arranque completo del contexto Spring y las migraciones Flyway.
- **Dictamen (H): APTO CON OBSERVACIONES** para seguir desplegando lo existente; **NO APTO** como "primera versión comercial" (§21): todavía no se puede completar una compra real (no hay pasarela real ni carrito ni panel).

## B. Estado por dominio (§3 y §17 Fase 1)

| Dominio del documento | Estado actual | Evidencia | Brecha principal |
|---|---|---|---|
| Multi-tenancy (§2.1, §5.2) | **Parcial** | `org_id` en todas las tablas y consultas; tenant del JWT/clave, nunca del cliente | Sin RLS; pruebas de aislamiento solo en tiendas e inventario |
| Multi-store (§2.2, §3.3) | **Iniciado en este PR** | `stores` + `V2__stores.sql` | Catálogo, precios, stock y pedidos aún no llevan `store_id`; dominios/SSL/canales |
| Organizaciones, usuarios, roles (§3.2) | **Delegado a Management** (ADR-003) | JWT con `org_id` y `role` | Solo dos roles (OWNER/MEMBER); sin permisos granulares ni alcance por tienda |
| Catálogo (§3.4) | **Mínimo** | `catalog_product` (SKU, nombre, precio) | Variantes, categorías, marcas, atributos, medios, colecciones, SEO, publicación por tienda |
| Precios (§3.5) | **Ausente** | Precio único en el producto | Listas de precio, vigencias, precios por canal/región/cliente, motor determinista |
| Inventario (§3.6) | **Parcial** | Stock por SKU con reservas idempotentes y `CHECK reserved <= on_hand` | Almacenes, **movimientos como fuente de verdad** (hoy `PUT onHand` sobrescribe: contradice la regla de §3.6), transferencias, alertas |
| Clientes (§3.12) | **Ausente** | El comprador es un correo en el checkout | Perfiles, direcciones, grupos, cuentas B2B |
| Carrito (§3.7) | **Ausente** | El checkout recibe las líneas directamente | Carrito anónimo/autenticado, fusión, validación de stock y precio |
| Checkout (§3.8) | **Parcial, robusto** | Saga con idempotencia, reintentos, compensación e intervención manual | Impuestos, cupones, métodos de envío, retiro en tienda |
| Pedidos (§3.9) | **Parcial** | Pedido con líneas y precios congelados | Historial de estados, cancelación manual, devoluciones, reembolsos, notas |
| Pagos (§3.10) | **Solo simulador** | `SandboxPaymentGateway`; el arranque falla con otro valor | Adaptador real (Nuvei o Stripe), webhooks firmados, conciliación |
| Envíos (§3.11) | **Mínimo** | Envío creado sin tarifa ni transportista | Zonas, tarifas, transportistas |
| Promociones, CMS, Builder, Automatización, Extensiones, Analítica, IA (§3.13–3.17, §7–9) | **Ausentes** | — | Fases 2–6 del documento |
| Panel administrativo (§17 Fase 1) | **Ausente** | No existe en ningún repositorio (`manager` es el panel de la plataforma, no del comerciante) | Decidir dónde vive (ver G) |
| API y contratos (§12) | **Parcial** | REST versionado `/api/v1/admin`, `/store/v1`; **OpenAPI ahora exportado y probado** (`docs/api/openapi.json`) | Errores RFC 9457, paginación/filtros uniformes, rate limiting |
| Eventos (§13) | **Parcial** | Outbox transaccional, relé al-menos-una-vez | Sin versión ni `correlationId` en el evento; solo consumidor: uso en Management |
| Auditoría (§14) | **Parcial** | Bitácora de la saga | Sin `AuditLog` de acciones administrativas |
| Suscripción y límites (§16) | **Parcial** | Entitlements fail-closed desde Management: productos, pedidos/mes y ahora tiendas | Management aún no publica `ecommerce.stores.max` |

## C. Desviaciones respecto al Documento Maestro

| # | El documento dice | El repositorio hace | Valoración | Propuesta |
|---|---|---|---|---|
| D1 | Persistencia con **Spring Data JPA** (§10.1) | **WebFlux + R2DBC** con SQL explícito (ADR-001) | Desviación consciente y documentada; reescribir sería un cambio destructivo sin beneficio demostrado | Mantener R2DBC; registrar en el documento maestro que ADR-001 prevalece. **Requiere su visto bueno.** |
| D2 | Moneda "con precisión decimal" (§11.7) | Entero en unidad menor (`bigint` centavos) | Equivalente y más seguro (sin redondeos); falla solo con monedas de 3 decimales | Mantener; añadir exponente por moneda cuando entre multimoneda |
| D3 | Inventario derivado de movimientos (§3.6) | `PUT /stock/{sku}` fija `on_hand` directamente | Incumple la regla fundamental | Introducir `inventory_movement` como fuente de verdad (PR de inventario) |
| D4 | Redis para caché (§10.1) | Caché de entitlements en memoria | Válido mientras haya una réplica | Redis al escalar a varias réplicas (§10.6: no antes de necesitarlo) |
| D5 | Rutas `/api/v1/storefront/*` (§12.2) | `/store/v1/*` | El documento dice que las rutas definitivas las fija OpenAPI | Mantener `/store/v1` (ya consumido por clientes); el contrato es `docs/api/openapi.json` |
| D6 | JDK no especificado | `jvmToolchain(25)` por defecto | Verificado también con JDK 21 (`-PjavaVersion=21`) | Sin cambio |

## D. Integraciones entre repositorios

| Integración | Estado | Nota |
|---|---|---|
| Commerce → Management (entitlements, uso, JWKS, token de servicio) | Contrato leído en ambos lados; **NO VERIFICADO** en ejecución | Management define `ecommerce.storefront_keys.max`, `ecommerce.locations.max`, etc. que Commerce **todavía no aplica**; los planes anuncian funciones (descuentos, multimoneda, B2B…) que no existen |
| Commerce → ERP / E-Invoicing | **Ausente** | §15 lo exige como opcional; depende de eventos versionados |
| Commerce ↔ infra (`servidor-app/docker-compose.yml`, `deploy.sh`) | Servicio `stuvcommerce-api` declarado con roles separados app/migrador | La nueva migración V2 se aplica sola al desplegar (Flyway); no requiere cambios de infra |

## E. Riesgos

| Prioridad | Riesgo | Estado |
|---|---|---|
| ALTO | Las pruebas solo se ejecutaban al publicar un tag; un PR podía romper `main` sin aviso | **CORREGIDO en este PR** (`.github/workflows/ci.yml`), pendiente de validarse en GitHub |
| ALTO | El checkout no puede cobrar dinero real (solo simulador) | PENDIENTE |
| MEDIO | `API_DOCS_ENABLED=true` no funcionaba: la cadena de seguridad por defecto denegaba `/v3/api-docs` | **CORREGIDO** (solo GET y solo si springdoc está activo) |
| MEDIO | Sin RLS: un error en una consulta podría cruzar tenants | PENDIENTE |
| MEDIO | Límite de tiendas: dos altas simultáneas podrían exceder el límite en 1 | Aceptado y documentado |
| BAJO | `[VERIFICAR]` en `libs.versions.toml` | Versiones resueltas y compilando (Boot 4.1.2, Kotlin 2.3.21, springdoc 3.2.0) |

## G. Plan priorizado (PRs pequeños)

1. **Tiendas (este PR)**: `stores`, V2, claves por tienda, OpenAPI exportado, CI en PR. ✔
2. **Catálogo v2**: variantes (opciones/atributos), categorías multinivel, marcas, publicación de producto por tienda (`catalog_publication (store_id, product_id, …)`). Aceptación: un producto publicado en dos tiendas con precio distinto; pedidos históricos intactos.
3. **Precios**: listas de precio por tienda y moneda con vigencia y prioridad; resolución determinista en servidor. Aceptación: pruebas de resolución con conflictos.
4. **Inventario por movimientos**: `inventory_movement` + almacenes; `PUT onHand` pasa a ser un ajuste registrado. Aceptación: el disponible se reconstruye desde movimientos.
5. **Clientes y carrito**: clientes y direcciones por organización; carrito anónimo → autenticado; checkout desde carrito.
6. **Pagos reales**: adaptador Nuvei o Stripe con webhooks firmados e idempotentes (requiere credenciales sandbox del proveedor).
7. **Panel administrativo**: ubicación pendiente de decisión.
8. **Endurecimiento transversal**: RLS, RFC 9457, `X-Request-Id`, auditoría administrativa.

## Pendientes en otros repositorios

- `management`: añadir el grant `ecommerce.stores.max` a cada plan de `stuvcommerce` (Starter 1, Professional 3, Business 10 propuestos). Mientras no exista, Commerce permite **una** tienda por organización.
- `manager`: ninguna pantalla de comercio; no debe mezclarse el panel del comerciante con el de la plataforma (§3.1).
