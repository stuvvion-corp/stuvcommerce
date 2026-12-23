import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { Refresh } from '@/components/refresh';
import { formatPrice } from '@/lib/format';
import { getCheckout, getStore } from '@/lib/store';

export const metadata: Metadata = { title: 'Tu compra', robots: { index: false } };

export default async function OrderPage({ params }: { params: Promise<{ id: string }> }) {
    const { id } = await params;
    if (!/^[0-9a-f-]{36}$/i.test(id)) notFound();
    const [checkout, { locale }] = await Promise.all([getCheckout(id), getStore()]);
    if (!checkout) notFound();
    const total = checkout.totalCents !== null && checkout.currency ? formatPrice(checkout.totalCents, checkout.currency, locale) : null;
    const done = checkout.status === 'COMPLETED';
    const failed = checkout.status === 'FAILED';
    return (
        <div className="empty">
            {done && <><h1>¡Gracias por tu compra!</h1><p>Tu pedido <strong>#{checkout.orderId?.slice(0, 8)}</strong>{total && ` por ${total}`} está confirmado.</p></>}
            {failed && <><h1>La compra no se completó</h1><p>No se te cobró nada y tu carrito se conserva.</p></>}
            {checkout.status === 'UNDER_REVIEW' && <><h1>Estamos revisando tu pago</h1><p>La tienda lo confirmará a mano. No hace falta que vuelvas a pagar.</p></>}
            {!done && !failed && checkout.status !== 'UNDER_REVIEW' && <><h1>Estamos confirmando tu pago</h1><p>Suele tardar unos segundos. No cierres esta página ni vuelvas a pagar.</p><Refresh /></>}
            <Link href={failed ? '/carrito' : '/'} className="button">{failed ? 'Volver al carrito' : 'Seguir comprando'}</Link>
        </div>
    );
}
