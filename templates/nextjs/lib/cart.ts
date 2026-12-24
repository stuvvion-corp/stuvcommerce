import 'server-only';
import { cookies } from 'next/headers';
import { cache } from 'react';
import { getCart, StoreError } from './store';

const COOKIE = 'carrito';

export const cartId = async () => (await cookies()).get(COOKIE)?.value;

/** Carrito de esta visita, o null si no hay ninguno o ya se compró. */
export const currentCart = cache(async () => {
    const id = await cartId();
    // Con la sesión vencida el carrito de la cuenta responde 401: se muestra vacío hasta volver a entrar.
    const cart = id ? await getCart(id).catch((e) => { if (e instanceof StoreError && e.status === 401) return null; throw e; }) : null;
    return cart && cart.status !== 'CONVERTED' ? cart : null;
});

export async function rememberCart(id: string) {
    (await cookies()).set(COOKIE, id, { httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', maxAge: 60 * 60 * 24 * 30 });
}
export async function forgetCart() { (await cookies()).delete(COOKIE); }
