import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { ProductList, type ListParams } from '@/components/product-list';
import { getCategories } from '@/lib/store';

type Props = { params: Promise<{ slug: string }>; searchParams: Promise<ListParams> };

async function find(params: Props['params']) {
    const { slug } = await params;
    const all = await getCategories();
    const category = all.find((c) => c.slug === slug) ?? notFound();
    return { category, children: all.filter((c) => c.parentId === category.id) };
}

export async function generateMetadata({ params }: Props): Promise<Metadata> {
    const { category } = await find(params);
    return { title: category.name, description: category.description || undefined, alternates: { canonical: `/categoria/${category.slug}` } };
}

export default async function CategoryPage({ params, searchParams }: Props) {
    const { category, children } = await find(params);
    return (
        <>
            <h1>{category.name}</h1>
            {category.description && <p className="lead">{category.description}</p>}
            {children.length > 0 && <nav className="chips" aria-label={`Dentro de ${category.name}`}>{children.map((c) => <Link key={c.id} href={`/categoria/${c.slug}`}>{c.name}</Link>)}</nav>}
            <ProductList path={`/categoria/${category.slug}`} category={category.slug} params={await searchParams} />
        </>
    );
}
