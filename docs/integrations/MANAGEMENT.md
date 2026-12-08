# Contrato con STUVVION Management

Management es la autoridad de identidad, planes, entitlements, uso y cobro de la suscripción. Commerce **no duplica** esas reglas: solo consume.

## 1. Identidad del cliente (panel)
Management emite JWT RS256 (issuer `TENANT_JWT_ISSUER`, claims `org_id` UUID y `role` `OWNER|MEMBER`). Commerce los verifica con `MANAGEMENT_JWKS_URI` (`/.well-known/jwks.json`). No hay login local. «Abrir StuvCommerce» desde el portal será `TENANT_LAUNCH_STUVCOMMERCE_URL` en Management (pendiente: existe la variable, falta el panel de destino).

## 2. Cuenta de servicio
`POST {MANAGEMENT_TOKEN_URL}` con `client_credentials` (`MANAGEMENT_CLIENT_ID=stuvvion-stuvcommerce`, `MANAGEMENT_CLIENT_SECRET`), scopes `entitlements:read usage:write`. Token de ~5 min, renovado ante `401`. Alta: `POST /api/v1/platform/service-accounts` en Management (secreto visible una sola vez).

## 3. Entitlements
`GET {MANAGEMENT_API_URL}/api/v1/organizations/{orgId}/entitlements?appKey=stuvcommerce`. Se mapean `status` (`TRIAL|ACTIVE` ⇒ activo) y los grants `ecommerce.products.max` y `ecommerce.orders.monthly`. Caché `PT2M`; si Management falla se usa el último valor hasta `PT15M` y después se **deniega** (fail-closed). Otros límites definidos en Management (`ecommerce.staff.max`, `locations.max`, `storefront_keys.max`, `currencies.max`, `custom_domains.max`, `discount_codes.max`, `transaction_fee.bps`) **aún no se aplican** en Commerce.

## 4. Uso
El evento `checkout.completed` del outbox se envía a `POST /api/v1/usage/events` con métrica `ecommerce.orders`, cantidad 1, `eventId` = id del outbox (idempotente ante reintentos). Un reintento nunca cuenta dos veces.

## 5. Responsabilidades
| Asunto | Dueño |
|---|---|
| Organización, usuarios del cliente, roles | Management |
| Plan, límites, exceso, facturación de la suscripción | Management |
| Tiendas, productos, pedidos, pagos de compradores | Commerce |
| Cobro de la suscripción del cliente a STUVVION | Management (Commerce **no** cobra suscripciones) |
