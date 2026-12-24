# Plan de implementación (priorizado)

Cada fase termina con: suite verde, migraciones probadas, OpenAPI actualizado, documentación al día. **No se avanza de fase sin aprobación.**

| Fase | Objetivo | Entregables | Criterio de aceptación |
|---|---|---|---|
| **0–1 (hecha)** | Descubrimiento y auditoría | Esta documentación | Aprobación del plan |
| **2 — Cimientos** | Que lo existente compile, sea seguro y verificable | CI; arreglar lo que salga de `test integrationTest`; errores RFC 9457; correlación y OTel; auditoría administrativa; pruebas de aislamiento; RLS; límite de tasa; `store_id` | `./gradlew clean test integrationTest` verde en CI; dos tenants no se ven; imagen construida y arrancada contra PostgreSQL real |
| **3 — Núcleo comercial** | Variantes, categorías, medios, listas de precio, clientes y direcciones, carrito, impuestos y envíos con tarifas, historial de pedidos, devoluciones | Migraciones `V2+`, APIs y pruebas por módulo | Cada módulo cumple la Definición de Hecho; precios solo del servidor |
| **4 — Pagos y logística reales** | Nuvei, luego Stripe; transportista; webhooks firmados; conciliación | Adaptadores idempotentes verificados en sandbox | Cobro/reembolso reales en sandbox; webhooks duplicados/desordenados seguros |
| **5 — B2B y promociones** | Cuentas de empresa, precios por contrato, RFQ/aprobaciones, motor de promociones | Módulos con reglas propias (no condicionales sueltos) | Pruebas deterministas de promociones y aprobaciones |
| **6 — Extensibilidad y endurecimiento** | Eventos/webhooks por tenant, base de plugins, rendimiento, DR | Informe de preparación para producción | Carga y recuperación demostradas |

## Ya decidido y pendiente de implementar (Fase 2, en orden)
1. CI con `test`, `integrationTest`, build de imagen, escaneo de secretos y dependencias.
2. Primera ejecución real y corrección de fallos con evidencia.
3. Pruebas de aislamiento y de concurrencia; RLS.
4. RFC 9457, `X-Request-Id`, métricas de negocio, OTel.
5. `Idempotency-Key` con hash del cuerpo (R-05).

## Funciones anunciadas por los planes de Management que **aún no existen** en Commerce
Informes, antifraude, personalización del checkout, dominios propios, personal/ubicaciones, y cotizaciones y aprobaciones B2B. Las tarjetas regalo, los precios en otras monedas (solo para mostrar), la caja y los clientes de empresa ya existen ([ADR-013](../decisions/ADR-013-tarjetas-regalo-caja-empresas-monedas.md)). Hasta implementarlas, los planes no deben prometerlas como disponibles.
