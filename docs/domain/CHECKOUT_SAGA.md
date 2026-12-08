# Checkout como Saga (orquestada)

## Por qué una saga y no una transacción
Reservar stock, crear el pedido, cobrar y crear el envío tocan contextos distintos (y en el futuro servicios/BD distintos), y el cobro es un sistema externo:
no existe un `ROLLBACK` que lo deshaga. Cada paso es una **transacción local** con una **acción inversa de negocio** (compensación). Compensar no es deshacer:
es otra operación (liberar stock, cancelar pedido, **reembolsar**). Por eso las compensaciones también pueden fallar y se reintentan hasta resolverse o escalarse a una persona.

## Orquestación (no coreografía)
Un coordinador (`SagaOrchestrator`) conoce el orden y decide cuándo compensar. Se eligió frente a coreografía porque el flujo es corto, secuencial y requiere
visibilidad/auditoría central del estado; con coreografía cada servicio reaccionaría a eventos y el flujo completo quedaría repartido y difícil de seguir.

| # | Paso | Acción | Compensación |
|---|---|---|---|
| 1 | `RESERVE_STOCK` | reserva atómica por SKU (`on_hand - reserved >= qty`) | liberar reserva |
| 2 | `CREATE_ORDER` | fija precios del catálogo, pedido `PENDING` | pedido `CANCELLED` |
| 3 | `CHARGE_PAYMENT` | cobro (clave de idempotencia = id de la saga) | reembolso |
| 4 | `CREATE_SHIPMENT` | envío + tracking | cancelar envío |
| 5 | `FINALIZE` | confirma stock (descuenta) y pedido `CONFIRMED` | — (solo se reintenta; nunca falla por negocio) |

Un fallo de negocio en el paso *i* compensa los pasos *i … 1* en orden inverso (incluye *i* por si dejó efectos parciales; toda compensación tolera "nada que deshacer").

## Garantías y cómo se logran
* **Estado durable**: `saga_instance` (+ `saga_line`) se confirma tras cada paso. Si el proceso muere se reanuda desde el último estado confirmado.
* **Un solo ejecutor por saga**: arrendamiento (`next_attempt_at` se adelanta 60 s al reclamarla) + bloqueo optimista por `version`. Si la instancia muere, el lease vence y `SagaRecoveryScheduler` la retoma; si pierde el lease a mitad, no escribe nada más.
* **Idempotencia**: cada paso y cada compensación son repetibles. `ref` = id de la saga en todas las tablas (`UNIQUE (org_id, ref)` + `ON CONFLICT DO NOTHING`); la `Idempotency-Key` del cliente mapea a la misma saga (mismo id determinista), de modo que un reintento del navegador no duplica pedido ni cobro. **La primera petición con esa clave manda**: no se compara el cuerpo de una repetición.
* **Reintentos con backoff exponencial** (2 s·2ⁿ, tope 5 min, 8 intentos). Agotados: `MANUAL_INTERVENTION` (no se abandona ni se da por buena), con evento `checkout.stuck` y endpoints para listar, ver historial y reanudar (rol OWNER).
* **Transactional Outbox**: el cambio de estado y el evento terminal (`checkout.completed|failed|stuck`) se escriben en la **misma transacción**; `OutboxRelayScheduler` los publica después (`FOR UPDATE SKIP LOCKED`, al-menos-una-vez). El consumidor (uso en Management) es idempotente por `eventId = id del outbox`.
* **Auditoría**: `saga_step_log` (solo inserciones) guarda paso, dirección (FORWARD/COMPENSATE), resultado y un código técnico — nunca datos personales ni mensajes de excepción.
* **Datos sensibles**: nunca llegan datos de tarjeta; solo un token opaco de la pasarela, que se borra de la BD en cuanto el cobro se confirma o la saga termina.

## Qué NO exige ISO 27001 aquí
ISO 27001 no obliga a una BD por microservicio; sí a control de acceso, trazabilidad, mínimo privilegio y gestión de incidentes. Hoy hay **una BD compartida con tablas por contexto**
(todas con `org_id`), roles separados migrador/aplicación y el log de auditoría arriba. Separar BD por contexto es un paso posterior posible gracias a que ningún contexto lee tablas ajenas.

## Máquina de estados
`RUNNING → COMPLETED` · `RUNNING → COMPENSATING → COMPENSATED` · `RUNNING|COMPENSATING → MANUAL_INTERVENTION → (resume) → RUNNING|COMPENSATING`.
Estados que ve el cliente: `PROCESSING`, `ROLLING_BACK`, `COMPLETED`, `FAILED`, `UNDER_REVIEW`.

## Limitaciones conocidas
* El primer intento corre dentro de la petición HTTP; si tarda, el cliente recibe `202` y consulta `GET /store/v1/checkouts/{id}`.
* Entre el cobro en la pasarela y guardar el resultado puede caer el proceso: el reintento usa la misma clave de idempotencia ante la pasarela, que debe devolver el mismo cobro (requisito del adaptador real).
* La recuperación hace sondeo periódico (5 s); no hay `LISTEN/NOTIFY`.
