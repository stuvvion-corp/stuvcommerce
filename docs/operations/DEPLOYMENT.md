# Despliegue y operación

## Requisitos
JDK 25 (parametrizable `JAVA_VERSION`), PostgreSQL 17 con TLS (dos roles: migrador y aplicación), Management accesible, proxy inverso con TLS y límites de tasa/tamaño (Caddy), Prometheus (opcional), contenedor.

## Variables (solo nombres; los valores van en el gestor de secretos)
`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATOR_USER`, `DB_MIGRATOR_PASSWORD`, `MANAGEMENT_API_URL`, `MANAGEMENT_JWKS_URI`, `MANAGEMENT_TOKEN_URL`, `MANAGEMENT_CLIENT_ID`, `MANAGEMENT_CLIENT_SECRET`, `MANAGEMENT_APP_KEY`, `TENANT_JWT_ISSUER`, `CORS_ALLOWED_ORIGINS`, `METRICS_USER`, `METRICS_PASSWORD`, `PAYMENTS_GATEWAY`, `RESEND_API_KEY` y `MAIL_FROM` (opcionales; sin las dos no se envía ni se encola ningún correo; el dominio de `MAIL_FROM` debe estar verificado en Resend), `INVOICING_URL`, `INVOICING_CLIENT_ID` e `INVOICING_CLIENT_SECRET` (opcionales; factura electrónica por pedido, ver [ADR-012](../decisions/ADR-012-factura-por-pedido.md)), `OBSERVABILITY_RETENTION` (opcional, `P60D`), `API_DOCS_ENABLED` (**false** en producción), `PORT` (8080), `SPRING_PROFILES_ACTIVE=prod`.

## Pasos
1. En Management: crear la cuenta de servicio `stuvvion-stuvcommerce` (scopes `entitlements:read usage:write`, `appKey=stuvcommerce`) y publicar los planes de Commerce.
2. Crear la BD y los roles; el migrador aplica Flyway al arrancar.
3. Construir: `docker build --build-arg JAVA_VERSION=25 -t stuvvion/stuvcommerce:X.Y.Z .` (el `Dockerfile` usa `build/libs/stuvcommerce.jar`).
4. Ejecutar con las variables; exponer solo a través del proxy (`/store/**` público, `/api/**` y `/actuator/**` restringidos por red o autenticación).
5. Verificar: `/actuator/health/readiness` UP; `GET /store/v1/products` con una clave de prueba; un checkout `sandbox` (`tok_ok`) completa; `tok_declined` falla y revierte; repetir la misma `Idempotency-Key` no duplica.
6. Prometheus: `/actuator/prometheus` con basic.

## Respaldos y continuidad
PITR o `pg_dump --format=custom` cifrado diario, retención 14 d + 8 sem + 6 meses fuera de la cuenta; RPO ≤ 15 min con PITR; RTO ≤ 2 h; **simulacro de restauración antes de producción y trimestral**. Redis no es requerido.

## Runbooks
| Síntoma | Causa probable | Acción |
|---|---|---|
| Checkouts en `UNDER_REVIEW` | Pasarela caída o fallo de compensación | `GET /api/v1/admin/checkouts/stuck` → revisar historial → corregir causa → `POST …/{id}/resume` |
| Todas las ventas denegadas | Management inaccesible > gracia, o suscripción inactiva | Verificar Management y la cuenta de servicio; ver ADR-005 |
| El outbox crece | Relé detenido o Management rechaza `usage/events` | Logs del relé; los eventos se reintentan; `outbox_pending` |
| App no arranca | `PAYMENTS_GATEWAY` distinto de `sandbox` o `nuvei`, `nuvei` sin una `PAYMENTS_CREDENTIALS_KEY` válida (32 bytes en base64), o JWKS inaccesible | Revisar variables y red |
| No llegan los correos | `GET /api/v1/admin/mail-settings` devuelve `available: false`, o Resend rechaza el remitente | Revisar `RESEND_API_KEY` y `MAIL_FROM`; los pendientes están en `notifications_mail` |
| Sobreventa sospechada | — | No debe ocurrir (`CHECK` en BD); revisar `inventory_reservation` y abrir incidente |

## Pendiente
CI/CD, `docker-compose` de referencia, trazas OTel, límite de tasa, alertas (sagas atascadas, backlog de outbox, errores 5xx).
