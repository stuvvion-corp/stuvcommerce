# Pruebas

## Suites existentes (escritas; **nunca ejecutadas**)
| Suite | Qué prueba | Requiere |
|---|---|---|
| `ArchitectureTest` | Dominio puro, contextos solo por `api`, controladores/DTO | JDK |
| `SagaMachineTest`, `SagaOrchestratorTest`, `CheckoutServiceTest` | Máquina de estados, compensaciones, reintentos, idempotencia (con fakes) | JDK |
| `EntitlementsTest` | Caché, gracia, fail-closed, mapeo de grants | JDK |
| `StoreKeyServiceTest` | Claves de tienda (hash, revocación) | JDK |
| `InventoryIT` | Reserva atómica sin sobreventa con PostgreSQL real | Docker (Testcontainers) |
| `StuvcommerceApplicationTests` | Arranque del contexto | según configuración |

## Ejecutar
```bash
./gradlew clean test                 # unitarias y arquitectura (sin Docker)
./gradlew integrationTest            # PostgreSQL real vía Testcontainers
```
## Brechas de prueba (obligatorias antes de producción)
1. **Aislamiento entre tenants** por contexto (dos organizaciones, mismo SKU).
2. **Concurrencia**: N compradores del mismo SKU → exactamente `on_hand` reservas; cero sobreventa.
3. **Saga con PostgreSQL real**: caída entre pasos, lease vencido, doble `resume`.
4. **Contrato**: OpenAPI generado vs. respuestas; errores RFC 9457.
5. **Migraciones**: `V1` aplica en BD vacía y el esquema coincide con las consultas.
6. **Seguridad**: JWT con issuer/audiencia/rol incorrectos, clave de tienda revocada, `MEMBER` intentando escribir.
7. Carga (k6): 50 RPS sostenidos de checkout con picos de 200; p95 ≤ 800 ms; error < 0,1 %.

## Evidencia
Hasta que se ejecute la suite no hay evidencia de funcionamiento. Registrar aquí fecha, comando, resultado literal y versión del commit tras cada ejecución.

## Pruebas de integración sin Docker
`TestDatabase` usa Testcontainers por defecto. Con una instancia PostgreSQL existente:
```bash
IT_JDBC_URL=jdbc:postgresql://127.0.0.1:5432/postgres IT_DB_USER=postgres IT_DB_PASSWORD=… ./gradlew integrationTest
```
Cada prueba crea su propia base de datos desechable (`it_<uuid>`), así que no toca datos existentes. Nunca apuntar a producción.
