# ADR-007 — Estilo de API
**Estado:** aceptada. REST `/store/v1` y `/api/v1/admin`; versionado en ruta; errores RFC 9457 (objetivo); paginación por cursor; idempotencia obligatoria en escrituras con efecto económico. **GraphQL:** no hasta que REST esté estable; si llega, solo invoca los mismos servicios de aplicación y aplica las mismas autorizaciones (sin lógica propia).
