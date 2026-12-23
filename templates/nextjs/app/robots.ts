import type { MetadataRoute } from 'next';

export default function robots(): MetadataRoute.Robots {
    return { rules: { userAgent: '*', disallow: ['/carrito', '/pagar', '/pedido/'] }, sitemap: new URL('/sitemap.xml', process.env.SITE_URL ?? 'http://localhost:3000').href };
}
