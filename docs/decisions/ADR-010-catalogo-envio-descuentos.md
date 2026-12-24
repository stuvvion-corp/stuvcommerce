# ADR-010 — Variantes, tarifas de envío y descuentos
**Estado:** aceptada.
- **Producto y variante:** el producto es la ficha; la variante es lo que se vende (SKU, precio, existencias). Un producto sin opciones tiene una sola variante. El resto del sistema sigue hablando por SKU.
- **Un solo cálculo del total:** `CheckoutPricer` sirve a la cotización y al cobro. El navegador solo envía el total que mostró; si no coincide, no se cobra.
- **Importes congelados al iniciar la compra:** nombre, precio, descuento y envío se guardan en la saga y pasan al pedido. Antes el precio se volvía a leer en un paso posterior y podía cambiar entre medias.
- **Usos de un código:** se gastan en la transacción que crea la compra y se devuelven si falla. «Un uso por cliente» se comprueba por correo, que en compras de invitado no está verificado.
- **Tarifas:** por país y por ciudad (sin distinguir tildes ni mayúsculas). Si el comercio tiene alguna activa, también las compras sin carrito deben elegir envío.
- **Guía de envío:** la escribe el comercio. El número que se generaba antes no correspondía a ningún transportista y se eliminó.
- **Reembolso:** siempre completo. El dinero va primero; el estado del pedido decide si se reponen las existencias, una sola vez.
- **Migración V5:** conserva sin uso las columnas antiguas de `catalog_product` para poder volver a la versión anterior. Tras volver atrás, los productos creados con la versión nueva no tendrían SKU para la antigua, así que solo es seguro antes de crear productos.

- **IVA por producto:** cada producto puede llevar 0, 5 o 15 %; sin valor usa la tarifa de la tienda. Se congela con la compra. El envío va con la tarifa de la tienda. A Nuvei se envía en `taxable_amount` solo lo gravado; si un carrito mezcla 5 y 15 %, `tax_percentage` es la de la parte mayor (no documentado: probar en sandbox). El redondeo necesita el visto bueno del contador.

**Pendiente:** precios y publicación por tienda, y cuotas de almacenamiento de fotos. No hay reembolsos parciales (ADR-012).
