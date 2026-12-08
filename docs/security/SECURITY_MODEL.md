# Modelo de seguridad

## Identidades
| Identidad | Cómo se autentica | Qué puede |
|---|---|---|
| Usuario de cliente (panel) | JWT RS256 de Management (JWKS, issuer fijo, `org_id` + `role`) | `OWNER`: leer y escribir su organización; `MEMBER`: leer |
| Frontend de tienda | `X-Store-Key` (hash SHA-256 en BD) | Solo `/store/v1/**` de su organización |
| Servicio (Management) | Token de cuenta de servicio emitido por Management | Commerce *llama* a Management (entitlements, uso); Management no escribe en Commerce |
| Prometheus | Basic (`METRICS_USER/PASSWORD`) | Solo `/actuator/prometheus` |
Commerce **no tiene login, registro ni contraseñas** (ADR-003). Los tokens de administradores de plataforma y de cuentas de servicio **no** se aceptan en el panel (issuer/claims distintos).

## Controles
| Amenaza | Control |
|---|---|
| Acceso entre organizaciones | `org_id` derivado del token/clave; filtro en repositorios; claves únicas por `org_id` (RLS planificado) |
| Fuga de la clave de tienda | Solo hash en BD; revocación inmediata; clave pública por diseño (solo permite comprar/leer catálogo) |
| Doble cobro/pedido por reintento | `Idempotency-Key` → saga única; `UNIQUE (org_id, ref)`; pasarela idempotente |
| Sobreventa | Reserva atómica + `CHECK (reserved <= on_hand)` |
| Manipulación de precios | El servidor fija precios desde el catálogo |
| Datos de tarjeta | **Nunca** llegan: solo token opaco de la pasarela, borrado tras el cobro |
| Confirmación falsa de pago | Solo respuesta de la pasarela / webhook firmado (pendiente de implementar con la pasarela real) |
| Exceso de peticiones | Límite de tasa en el borde (pendiente en la app) |
| Inyección SQL | R2DBC con parámetros enlazados; sin SQL dinámico con entrada de usuario |
| Secretos | Solo por entorno; `.env.example` contiene nombres; imagen sin secretos |
| Logs | Sin tokens, contraseñas ni datos de pago; sin PII en logs de saga (código técnico) |
| Contenedor | Usuario no root (10001), `tini`, JRE mínimo; recomendado FS de solo lectura |
| Degradación de Management | *Fail-closed* tras la gracia (15 min): se deniega el checkout, no se salta el límite |

## Alineación con normas (mapeo de controles, **no certificación**)
| Norma | Controles relacionados |
|---|---|
| ISO/IEC 27001:2022 Anexo A | A.5.15–5.18 control de acceso (roles, claves), A.8.5 autenticación, A.8.15–8.16 registro y monitoreo, A.8.24 criptografía, A.8.25–8.29 desarrollo seguro, A.8.13 respaldos |
| ISO/IEC 27034 / OWASP ASVS, API Security Top 10 | Validación de entrada, autorización por objeto, límites de recursos, gestión de secretos |
| ISO/IEC 27005 | Registro de riesgos (`RISK_REGISTER.md`) |
| ISO/IEC 22301 | Continuidad: RPO/RTO y simulacro de restauración (`operations/DEPLOYMENT.md`) |
| PCI DSS | Alcance reducido (SAQ A): sin datos de tarjeta; el cobro es del proveedor |
| LOPDP (Ecuador) | Minimización (correo y dirección solo para el pedido), derechos del titular y retención: pendientes de política |

## Requisitos de seguridad antes de producción
Pasarela real con webhooks firmados · pruebas de aislamiento entre tenants · límite de tasa · escaneo de dependencias y secretos en CI · rotación de claves de servicio (90 días) · política de retención de datos personales de pedidos.
