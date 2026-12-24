import type { Metadata } from 'next';
import { redirect } from 'next/navigation';
import { saveReminders, signOut } from './actions';
import { formatPrice } from '@/lib/format';
import { customerToken } from '@/lib/session';
import { getMe, getMyOrders, getStore, StoreError } from '@/lib/store';
import type { Order } from '@/lib/types';

export const metadata: Metadata = { title: 'Mi cuenta', robots: { index: false } };

function status({ status, shipment }: Order) {
    if (status === 'CANCELLED') return 'Cancelado';
    if (status === 'REFUNDED') return 'Reembolsado';
    if (status === 'PENDING') return 'Confirmando el pago';
    return shipment?.status === 'DELIVERED' ? 'Entregado' : shipment?.status === 'SHIPPED' ? 'En camino' : 'Preparando';
}

export default async function AccountPage() {
    if (!(await customerToken())) redirect('/cuenta/entrar');
    const data = await Promise.all([getMe(), getMyOrders(), getStore()]).catch((e) => { if (e instanceof StoreError && e.status === 401) return null; throw e; });
    if (!data) redirect('/cuenta/entrar');
    const [me, orders, { locale }] = data;
    const date = new Intl.DateTimeFormat(locale, { dateStyle: 'medium' });
    return (
        <>
            <h1>Hola, {me.name}</h1>
            <p className="muted">{me.email}</p>
            <h2>Tus pedidos</h2>
            {orders.items.length === 0 ? <p>Todavía no tienes pedidos con esta cuenta.</p> : (
                <ul className="orders">
                    {orders.items.map((o) => (
                        <li key={o.id}>
                            <p><strong>#{o.id.slice(0, 8)}</strong> <span>{status(o)}</span> <span className="muted">{date.format(new Date(o.createdAt))}</span> <strong>{formatPrice(o.totalCents, o.currency, locale)}</strong></p>
                            <p className="muted">{o.lines.map((l) => `${l.quantity} × ${l.name}`).join(', ')}</p>
                            {o.shipment?.tracking && <p>Guía {o.shipment.carrier} {o.shipment.trackingUrl ? <a href={o.shipment.trackingUrl} rel="noreferrer" target="_blank">{o.shipment.tracking}</a> : o.shipment.tracking}</p>}
                        </li>
                    ))}
                </ul>
            )}
            <h2>Avisos</h2>
            <form action={saveReminders} className="account-row">
                <label className="option"><input type="checkbox" name="cartReminders" defaultChecked={me.cartReminders} /><span>Avísame por correo si dejo productos en el carrito</span></label>
                <button className="quiet">Guardar</button>
            </form>
            <form action={signOut}><button className="quiet">Cerrar sesión</button></form>
        </>
    );
}
