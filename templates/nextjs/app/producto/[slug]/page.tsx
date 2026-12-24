import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { Approx } from '@/components/approx';
import { ProductBuyer } from '@/components/product-buyer';
import { displayCurrency } from '@/lib/currency';
import { getProduct, getStore } from '@/lib/store';

type Props = { params: Promise<{ slug: string }> };

const find = async (params: Props['params']) => (await getProduct((await params).slug)) ?? notFound();

export async function generateMetadata({ params }: Props): Promise<Metadata> {
    const p = await find(params);
    const title = p.seoTitle ?? p.name;
    const description = p.seoDescription ?? (p.description.slice(0, 160) || undefined);
    return { title, description, alternates: { canonical: `/producto/${p.slug}` }, openGraph: { title, description, images: p.images.slice(0, 1).map((i) => ({ url: i.url, alt: i.alt ?? p.name })) } };
}

export default async function ProductPage({ params }: Props) {
    const [product, { locale }, display] = await Promise.all([find(params), getStore(), displayCurrency()]);
    const lowest = Math.min(...product.variants.map((v) => v.priceCents));
    const structured = {
        '@context': 'https://schema.org', '@type': 'Product', name: product.name, description: product.description || undefined, image: product.images.map((i) => i.url),
        brand: product.brand ? { '@type': 'Brand', name: product.brand } : undefined,
        offers: product.variants.map((v) => ({
            '@type': 'Offer', sku: v.sku, price: (v.priceCents / 100).toFixed(2), priceCurrency: product.currency, availability: `https://schema.org/${v.available > 0 ? 'InStock' : 'OutOfStock'}`,
        })),
    };
    return (
        <>
            <ProductBuyer product={product} locale={locale} />
            {display && <p>En otra moneda, desde<Approx cents={lowest} locale={locale} />. El cobro es en {product.currency}.</p>}
            <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(structured).replace(/</g, '\\u003c') }} />
        </>
    );
}
