# Contrato con StuvGraph (CMS)

StuvGraph **presenta**; Commerce **vende**. Ninguno lee la base de datos del otro.

| Dirección | Mecanismo | Contenido |
|---|---|---|
| Frontend/StuvGraph → Commerce | REST `GET /store/v1/products` con `X-Store-Key` | Catálogo a la venta; con `ids` devuelve los productos elegidos en una entrada |
| StuvGraph → frontend | GraphQL/REST de StuvGraph | Contenido editorial; una entrada de contenido referencia un producto **solo por su `id`** (referencia opaca que no cambia; el slug y el SKU sí pueden cambiar) |
| Commerce → StuvGraph (futuro) | Webhook firmado `product.updated` | Revalidar la caché de la página del producto |
Reglas: un producto no se modela como contenido del CMS; el precio y el stock **siempre** se leen de Commerce en tiempo de venta; el CMS no almacena precios. La migración de datos históricos del CMS: `operations/MIGRATION_FROM_CMS.md`.
