# StuvCommerce

Motor de comercio **API-first, headless y multi-tenant** de STUVVION (ZXHUB S.A.S.). Kotlin 2.3 · Spring Boot 4 (WebFlux, corrutinas) · R2DBC · PostgreSQL · Flyway · arquitectura hexagonal verificada con ArchUnit. Integración por **APIs · eventos (outbox) · saga**.

**No tiene login, registro, planes ni cobro de suscripción:** eso es de STUVVION Management (identidad por JWT/JWKS, entitlements y uso por API). **No es un CMS:** StuvGraph presenta; Commerce vende.

## Estado (2026-12-23)
Catálogo con variantes, categorías y buscador; existencias; carrito; compradores con cuenta o invitados; tarifas de envío; códigos de descuento; tarjetas regalo; punto de venta (venta de mostrador); clientes de empresa con descuento y crédito; precios orientativos en otras monedas; cobro con Nuvei por comercio; guía de envío y reembolso; correos de pedido al comprador y al comercio; recuperación de contraseña y aviso de carrito abandonado; factura electrónica por pedido (Ecuador, con el servicio de facturación de STUVVION); plantilla de tienda en [`templates/nextjs`](templates/README.md). Todo probado contra PostgreSQL real. **Faltan:** impuestos por producto (hoy un IVA único por comercio), precios por tienda, transportistas conectados, y cotizaciones y aprobaciones B2B. Detalle y plan: [auditoría](docs/architecture/STUVCOMMERCE_ARCHITECTURE_AUDIT.md) · [roadmap](docs/roadmap/ROADMAP.md).

## API
- Tienda (`X-Store-Key`): `GET /store/v1/{products,categories}`, `/store/v1/carts`, `POST /store/v1/checkouts` (`Idempotency-Key` obligatoria), `GET /store/v1/checkouts/{id}`.
- Panel (JWT de cliente de Management): `/api/v1/admin/{products,categories,stock,orders,shipping-rates,discounts,gift-cards,pos,customers,payments,store-keys,mail-settings,invoicing,checkouts}`; escritura solo `OWNER`, salvo la caja (`pos`), que usa cualquier persona de la organización.
- Operación: `/actuator/health`, `/actuator/prometheus` (basic). OpenAPI solo con `API_DOCS_ENABLED=true`.

## Ejecutar
```bash
cp .env.example .env            # solo nombres; los valores van en el gestor de secretos o tu entorno
./gradlew clean test            # unitarias + arquitectura (sin Docker)
./gradlew integrationTest       # PostgreSQL real (Testcontainers, requiere Docker)
./gradlew bootRun
psql "$DATABASE_URL" -v org_id=<uuid> -f ops/seed/dev-seed.sql   # datos de desarrollo
```

## Documentación
| Carpeta | Contenido |
|---|---|
| [docs/PRODUCT_VISION.md](docs/PRODUCT_VISION.md) | Visión, límites y actores |
| [docs/architecture/](docs/architecture) | Auditoría, arquitectura objetivo, fronteras de módulos, tenancy |
| [docs/domain/](docs/domain) | Modelo de dominio y saga de checkout |
| [docs/api/](docs/api) | Contrato REST |
| [docs/security/](docs/security) | Modelo de seguridad y registro de riesgos |
| [docs/integrations/](docs/integrations) | Management, StuvGraph, pasarelas y proveedores |
| [docs/decisions/](docs/decisions) | ADR-001…012 |
| [docs/operations/](docs/operations) | Despliegue, runbooks, traspaso desde el CMS |
| [docs/testing/](docs/testing) | Estrategia y evidencia |
| [docs/roadmap/](docs/roadmap) | Plan por fases con criterios de aceptación |
