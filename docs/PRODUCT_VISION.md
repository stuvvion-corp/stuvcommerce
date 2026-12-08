# StuvCommerce — visión de producto

**StuvCommerce** es el motor de comercio de STUVVION: una plataforma **API-first, headless, multi-tenant (SaaS)** para vender por internet, diseñada para crecer de B2C simple a B2B y empresa sin reescribir el núcleo. Producto de STUVVION (ZXHUB S.A.S.).

## Qué es y qué no es
| Es | No es |
|---|---|
| Fuente de verdad de **productos, precios, stock, pedidos, pagos y envíos** de una tienda | Un CMS ni un constructor de tiendas visual (eso es StuvGraph y los frontends que lo consumen) |
| Una API estable (`/store/v1`, `/api/v1/admin`) consumible por webs, apps, POS, agentes | Un plugin de WordPress ni un módulo de StuvGraph |
| Un servicio independiente con su propia base de datos | Un sistema de planes/cobro/identidad (los provee **Management**) |

## Posicionamiento
*API-First Hybrid Commerce Platform.* Principios: API-first · híbrido B2C/B2B/Enterprise · composable · multi-tenant · headless · extensible · listo para empresa (seguridad, auditoría, observabilidad) · SaaS primero con despliegue privado posible · contratos estables y versionados.

## Cómo encaja en STUVVION
```
 Management (identidad, planes, entitlements, uso, cobro de la suscripción)
      │ JWT de cliente (JWKS) · entitlements · usage events
      ▼
 StuvCommerce  ◀── API de tienda (X-Store-Key) ── sitios, apps, StuvGraph (presentación)
      │ webhooks/eventos (outbox)
      ▼
 pasarelas de pago · transportistas · impuestos · ERP/CRM (adaptadores)
```
Reglas de propiedad: Commerce es dueño del dato comercial; StuvGraph puede **presentar** productos pero nunca los copia como modelo de contenido; ninguna app lee la base de datos de otra; la identidad y los límites del plan los decide Management.

## Quién lo usa
| Actor | Identidad | Acceso |
|---|---|---|
| Propietario/miembro de la organización cliente | Cuenta de cliente de Management (JWT RS256) | Panel/API admin (`/api/v1/admin/**`); escritura solo `OWNER` |
| Frontend de la tienda (web/app) | Clave de tienda `sck_…` | `/store/v1/**` |
| Servicios internos (Management ↔ Commerce) | Cuenta de servicio (client credentials) | Entitlements y uso |
| Comprador final | **No tiene cuenta** (hoy: correo + dirección en el checkout) | Solo vía el frontend |

## Estado de producto (2026-11-30)
Existe y está escrito el **núcleo transaccional**: catálogo por SKU → stock con reserva atómica → pedido con precios congelados → pago (simulador) → envío, orquestado por una **saga con compensaciones**, outbox y reporte de uso a Management. No existe aún: variantes, clientes y direcciones persistentes, carritos, promociones, impuestos, envíos con tarifas, devoluciones, B2B, multi-tienda, pasarelas reales, panel. Ver `roadmap/ROADMAP.md`. **Nada se ha compilado todavía.**
