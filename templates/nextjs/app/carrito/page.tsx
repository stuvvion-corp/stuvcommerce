import type { Metadata } from 'next';
import Link from 'next/link';
import { Approx } from '@/components/approx';
import { CartLines } from '@/components/cart-lines';
import { currentCart } from '@/lib/cart';
import { formatPrice } from '@/lib/format';
import { getStore } from '@/lib/store';

export const metadata: Metadata = { title: 'Carrito', robots: { index: false } };

export default async function CartPage() {
    const [cart, { locale }] = await Promise.all([currentCart(), getStore()]);
    if (!cart?.lines.length) return <div className="empty"><h1>Tu carrito está vacío</h1><Link href="/" className="button">Ver productos</Link></div>;
    return (
        <>
            <h1>Carrito</h1>
            <CartLines lines={cart.lines} currency={cart.currency} locale={locale} />
            <div className="cart-total">
                <p><span>Subtotal</span><strong>{formatPrice(cart.subtotalCents, cart.currency, locale)}<Approx cents={cart.subtotalCents} locale={locale} /></strong></p>
                <p className="muted">El envío y los descuentos se calculan al pagar.</p>
                {cart.readyForCheckout ? <Link href="/pagar" className="button">Ir a pagar</Link> : <p className="error">Corrige los productos marcados para poder pagar.</p>}
            </div>
        </>
    );
}
