import type { Metadata } from 'next';
import { redirect } from 'next/navigation';
import { CheckoutForm } from '@/components/checkout-form';
import { currentCart } from '@/lib/cart';
import { customerToken } from '@/lib/session';
import { getMe, getPaymentConfig, getQuote, getStore } from '@/lib/store';

export const metadata: Metadata = { title: 'Pagar', robots: { index: false } };

export default async function CheckoutPage() {
    const [cart, payment, { locale }] = await Promise.all([currentCart(), getPaymentConfig(), getStore()]);
    if (!cart?.readyForCheckout) redirect('/carrito');
    if (!payment) return <div className="empty"><h1>Todavía no se puede pagar</h1><p>Esta tienda aún no ha activado los cobros. Tu carrito se conserva.</p></div>;
    const countries = (process.env.STORE_COUNTRIES ?? 'EC').split(',').map((c) => c.trim().toUpperCase()).filter(Boolean);
    // Con sesión, el correo de la cuenta viene puesto.
    const email = (await customerToken()) ? (await getMe().catch(() => null))?.email : undefined;
    return <CheckoutForm email={email} lines={cart.lines} initial={await getQuote(cart.id, {})} payment={payment} countries={countries} locale={locale} />;
}
