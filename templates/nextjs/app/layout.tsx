import type { Metadata } from 'next';
import Link from 'next/link';
import type { ReactNode } from 'react';
import { currentCart } from '@/lib/cart';
import { getCategories, getStore } from '@/lib/store';
import { chooseCurrency } from './currency-action';
import { displayCurrency } from '@/lib/currency';
import './globals.css';

export async function generateMetadata(): Promise<Metadata> {
    const { name } = await getStore();
    return { metadataBase: new URL(process.env.SITE_URL ?? 'http://localhost:3000'), title: { default: name, template: `%s · ${name}` }, openGraph: { siteName: name, type: 'website' } };
}

export default async function RootLayout({ children }: { children: ReactNode }) {
    const [store, categories, cart] = await Promise.all([getStore(), getCategories(), currentCart().catch(() => null)]);
    const count = cart?.itemCount ?? 0;
    const currencies = Object.keys(store.displayRates ?? {});
    const display = currencies.length ? await displayCurrency() : null;
    return (
        <html lang={store.locale.slice(0, 2)}>
            <body>
                <header className="site">
                    <Link href="/" className="brand">{store.name}</Link>
                    <form action="/" role="search"><input type="search" name="buscar" placeholder="Buscar productos" aria-label="Buscar productos" /></form>
                    {currencies.length > 0 && (
                        <form action={chooseCurrency} className="currency" key={display?.currency ?? store.currency}>
                            <select name="moneda" defaultValue={display?.currency ?? ''} aria-label="Ver precios en"><option value="">{store.currency}</option>{currencies.map((c) => <option key={c} value={c}>{c}</option>)}</select>
                            <button className="quiet">Ver</button>
                        </form>
                    )}
                    <Link href="/cuenta" className="cart-link">Mi cuenta</Link>
                    <Link href="/carrito" className="cart-link">Carrito{count > 0 && <span className="count" aria-label={`${count} productos`}>{count}</span>}</Link>
                    {categories.length > 0 && (
                        <nav aria-label="Categorías">{categories.filter((c) => !c.parentId).map((c) => <Link key={c.id} href={`/categoria/${c.slug}`}>{c.name}</Link>)}</nav>
                    )}
                </header>
                <main>{children}</main>
                <footer className="site">© {new Date().getFullYear()} {store.name}</footer>
            </body>
        </html>
    );
}
