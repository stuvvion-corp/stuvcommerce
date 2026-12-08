# Traspaso de datos de comercio: StuvGraph (CMS) → StuvCommerce

**Situación (2026-11-30):** el CMS ya **no contiene** código ni tablas de creación de comercio (headless puro). Las bases de datos antiguas del CMS pueden conservar tablas de comercio con datos; `docs/MIGRACION-LEGACY.md` del CMS describe cómo no perderlas. Commerce nace como servicio propio y **no importa automáticamente** nada.

| Etapa | Qué | Criterio de salida |
|---|---|---|
| 0 (hecha) | CMS sin auth, pagos, planes ni comercio (Management y Commerce los reemplazan) | Suite del CMS verde |
| 1 | Commerce compila y pasa `test integrationTest` | Fase 2 del roadmap |
| 2 | Adaptador real de `PaymentGateway` verificado en sandbox | Cobro/reembolso reales en sandbox |
| 3 | Frontend (`website`) usa `/store/v1/*` para la tienda | E2E de compra |
| 4 | **Importación** de catálogo y pedidos históricos desde la copia del CMS (script por organización, ejecutado fuera del servicio, con `org_id` explícito) | Conteos y totales coinciden; informe de discrepancias |
| 5 | Retirar tablas legadas del CMS (`CMS_FORCE_DROP_COMMERCE_TABLES`) | Exportación verificada |

**Diferencias de modelo a decidir en la etapa 4:** Commerce usa SKU plano (sin variantes/atributos/colecciones/reseñas del CMS), precios en céntimos enteros y una moneda por pedido; clientes y direcciones aún no existen. Antes de importar datos hay que implementar los módulos correspondientes (Fase 3 del roadmap) o aceptar la pérdida de esos campos.
