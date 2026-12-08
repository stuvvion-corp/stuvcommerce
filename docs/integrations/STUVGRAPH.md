# Contrato con StuvGraph (CMS)

StuvGraph **presenta**; Commerce **vende**. Ninguno lee la base de datos del otro.

| Dirección | Mecanismo | Contenido |
|---|---|---|
| Frontend/StuvGraph → Commerce | REST `GET /store/v1/products` con `X-Store-Key` | Catálogo vendible (SKU, nombre, precio, moneda) |
| StuvGraph → frontend | GraphQL/REST de StuvGraph | Contenido editorial; una entrada de contenido referencia un producto **solo por SKU** (referencia opaca) |
| Commerce → StuvGraph (futuro) | Webhook firmado `product.updated` | Revalidar la caché de la página del producto |
Reglas: un producto no se modela como contenido del CMS; el precio y el stock **siempre** se leen de Commerce en tiempo de venta; el CMS no almacena precios. La migración de datos históricos del CMS: `operations/MIGRATION_FROM_CMS.md`.
