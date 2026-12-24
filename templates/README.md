# Plantillas de tienda

## `nextjs/`
Tienda completa lista para publicar: catálogo con buscador, orden y páginas; categorías; producto con variantes; carrito; envío, descuento, tarjeta regalo, compra a crédito para clientes de empresa, datos para la factura electrónica y pago con tarjeta; precios orientativos en otras monedas; página del pedido; cuenta del comprador (registro, entrada, recuperación de contraseña, pedidos y permiso de avisos de carrito); SEO (datos estructurados, `sitemap.xml`, `robots.txt`); modo claro y oscuro. Next.js 16 y React 19, sin otras dependencias.

```bash
cp -r templates/nextjs mi-tienda && cd mi-tienda
cp .env.example .env.local      # pega la clave de App de StuvCommerce › Tiendas › Claves de tienda
npm install && npm run dev
```

- **Marca:** colores, tipografía y esquinas están en las variables del principio de `app/globals.css`.
- **La clave de tienda no llega al navegador:** todas las llamadas a la API salen del servidor (`lib/store.ts`).
- **La tarjeta no pasa por tu servidor:** el navegador la envía a Nuvei y la tienda recibe un token.
- **Reintentar un pago no cobra dos veces:** se repite la misma `Idempotency-Key` hasta conocer el resultado.
- **Modo de prueba:** mientras la API use la pasarela `sandbox` se avisa en el pago y no se cobra nada.

**Pendiente:** libreta de direcciones en la cuenta, reto 3DS y más de un idioma.
