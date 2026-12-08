# ADR-006 — Base de datos y migraciones
**Estado:** aceptada. PostgreSQL; UUID; dinero en céntimos enteros; `org_id` en todas las tablas; JSONB solo para datos realmente semiestructurados; **nunca se edita una migración publicada** (toda corrección = `V2+`); cada migración con prueba de integración; roles separados migrador/aplicación; RLS como defensa adicional (Fase 2).
