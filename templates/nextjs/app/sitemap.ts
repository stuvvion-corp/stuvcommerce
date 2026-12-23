import type { MetadataRoute } from 'next';
import { getCategories, getProducts } from '@/lib/store';

export const dynamic = 'force-dynamic';

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
    const url = (path: string) => ({ url: new URL(path, process.env.SITE_URL ?? 'http://localhost:3000').href });
    const products: string[] = [];
    for (let page: number | null = 1; page && page <= 100;) {
        const result = await getProducts({ page, limit: 100 });
        products.push(...result.items.map((p) => p.slug));
        page = result.nextPage;
    }
    return [url('/'), ...(await getCategories()).map((c) => url(`/categoria/${c.slug}`)), ...products.map((slug) => url(`/producto/${slug}`))];
}
