import { ProductList, type ListParams } from '@/components/product-list';

export default async function Home({ searchParams }: { searchParams: Promise<ListParams> }) {
    const params = await searchParams;
    return (
        <>
            <h1>{params.buscar ? `Resultados de «${params.buscar}»` : 'Productos'}</h1>
            <ProductList path="/" params={params} />
        </>
    );
}
