import Link from 'next/link';
import { getProducts, getStore } from '@/lib/store';
import { formatPrice } from '@/lib/format';
import { Approx } from './approx';

const SORTS = [['NEWEST', 'Más nuevos'], ['PRICE_ASC', 'Precio: de menor a mayor'], ['PRICE_DESC', 'Precio: de mayor a menor'], ['NAME', 'Nombre']] as const;

export type ListParams = { buscar?: string; orden?: string; pagina?: string };

export async function ProductList({ path, category, params }: { path: string; category?: string; params: ListParams }) {
    const page = Math.max(1, Number.parseInt(params.pagina ?? '1', 10) || 1);
    const sort = SORTS.find(([value]) => value === params.orden)?.[0] ?? 'NEWEST';
    const [{ items, nextPage }, { locale }] = await Promise.all([getProducts({ query: params.buscar, category, sort, page }), getStore()]);
    const link = (n: number) => `${path}?${new URLSearchParams({ ...(params.buscar && { buscar: params.buscar }), ...(sort !== 'NEWEST' && { orden: sort }), pagina: String(n) })}`;

    if (!items.length) return <p className="empty">{params.buscar ? `No encontramos nada para «${params.buscar}».` : 'Todavía no hay productos aquí.'}</p>;
    return (
        <>
            <form className="sort" action={path}>
                {params.buscar && <input type="hidden" name="buscar" value={params.buscar} />}
                <label>Ordenar por <select name="orden" defaultValue={sort}>{SORTS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select></label>
                <button className="quiet">Aplicar</button>
            </form>
            <ul className="products">
                {items.map((p) => (
                    <li key={p.id}>
                        <Link href={`/producto/${p.slug}`}>
                            {/* La foto puede venir de cualquier dominio: next/image pediría autorizarlo antes. */}
                            {p.image ? <img src={p.image.url} alt={p.image.alt ?? ''} loading="lazy" /> : <span className="no-photo" aria-hidden>{p.name.slice(0, 1)}</span>}
                            <h3>{p.name}</h3>
                            <p>
                                {p.maxPriceCents > p.priceCents && 'Desde '}{formatPrice(p.priceCents, p.currency, locale)}
                                <Approx cents={p.priceCents} locale={locale} />
                                {p.compareAtCents && <> <s>{formatPrice(p.compareAtCents, p.currency, locale)}</s></>}
                                {!p.available && <span className="muted"> · Agotado</span>}
                            </p>
                        </Link>
                    </li>
                ))}
            </ul>
            {(page > 1 || nextPage) && (
                <nav className="pages" aria-label="Páginas">
                    {page > 1 && <Link href={link(page - 1)}>Anterior</Link>}
                    {nextPage && <Link href={link(nextPage)}>Siguiente</Link>}
                </nav>
            )}
        </>
    );
}
