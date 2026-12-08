# Registro de riesgos

Escala: probabilidad y impacto 1–5; riesgo = P×I. Revisar cada trimestre y tras cada incidente.

| ID | Riesgo | P | I | Riesgo | Tratamiento | Estado |
|---|---|---|---|---|---|---|
| RK-01 | Fuga de datos entre organizaciones | 2 | 5 | 10 | Pruebas de aislamiento, RLS, revisión de consultas | Abierto |
| RK-02 | Doble cobro ante reintentos o caída | 2 | 5 | 10 | Idempotencia extremo a extremo; sandbox de la pasarela antes de producción | Parcial |
| RK-03 | Pago confirmado sin pedido (o al revés) | 2 | 4 | 8 | Saga con compensación + intervención manual + conciliación diaria | Parcial |
| RK-04 | Sobreventa por concurrencia | 1 | 4 | 4 | Reserva atómica + `CHECK` en BD + `InventoryIT` | Mitigado (sin ejecutar) |
| RK-05 | Caída de Management bloquea ventas | 3 | 3 | 9 | Caché + gracia; política por límite (ADR-005) | Abierto |
| RK-06 | Abuso de la API pública (scraping, DoS) | 3 | 3 | 9 | Rate limit en borde y app, límites de tamaño | Abierto |
| RK-07 | Compromiso de la cuenta de servicio | 2 | 4 | 8 | Scopes mínimos, rotación 90 d, auditoría en Management | Parcial |
| RK-08 | Pérdida de la base de datos | 2 | 5 | 10 | PITR/backups cifrados, simulacro trimestral | Abierto |
| RK-09 | Código nunca compilado/probado llega a producción | 4 | 4 | 16 | Puerta de CI obligatoria (`test integrationTest`) | **Abierto — crítico** |
| RK-10 | Dependencia vulnerable | 3 | 3 | 9 | Dependabot/OSV, SBOM | Abierto |
| RK-11 | Datos personales retenidos sin política | 3 | 3 | 9 | Retención y supresión (LOPDP) | Abierto |
