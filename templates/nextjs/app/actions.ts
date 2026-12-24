'use server';

import { revalidatePath } from 'next/cache';
import { cartId, currentCart, forgetCart, rememberCart } from '@/lib/cart';
import { forgetCustomer } from '@/lib/session';
import { getQuote, getStore, openCart, payCart, putItem, StoreError } from '@/lib/store';
import type { Checkout, PayInput, Quote, QuoteInput } from '@/lib/types';

type Result<T> = { ok: true; value: T } | { ok: false; error: string };

/** Los errores de una acción llegan al navegador sin su mensaje: por eso se devuelven como resultado. */
async function attempt<T>(run: () => Promise<T>, conflict: string): Promise<Result<T>> {
    try {
        return { ok: true, value: await run() };
    } catch (e) {
        if (e instanceof StoreError && e.status === 401) {
            await forgetCustomer(); await forgetCart();
            return { ok: false, error: 'Tu sesión venció. Inténtalo otra vez o entra de nuevo.' };
        }
        if (e instanceof StoreError && e.status === 409) return { ok: false, error: e.message.startsWith('price_changed') ? 'Algún precio cambió. Revisa el total y vuelve a pagar.' : e.message.startsWith('discount_') ? 'El código de descuento ya no se puede usar. Quítalo para continuar.' : e.message.startsWith('gift_card_') ? 'La tarjeta regalo cambió. Revisa el total o quítala.' : e.message.startsWith('credit_') ? 'Tu crédito no alcanza para esta compra. Paga con tarjeta.' : conflict };
        if (e instanceof StoreError && e.status === 404) return { ok: false, error: 'Este producto ya no está a la venta.' };
        if (e instanceof StoreError && e.status === 400) return { ok: false, error: 'Revisa los datos: hay alguno que no es válido.' };
        console.error('StuvCommerce:', e);
        return { ok: false, error: 'La tienda no responde. Inténtalo en un momento.' };
    }
}

export async function addToCart(sku: string, quantity: number): Promise<Result<null>> {
    const result = await attempt(async () => {
        let cart = await currentCart();
        if (!cart) {
            cart = await openCart((await getStore()).currency);
            await rememberCart(cart.id);
        }
        const already = cart.lines.find((l) => l.sku === sku)?.quantity ?? 0;
        const next = await putItem(cart.id, sku, already + quantity);
        if (next.lines.find((l) => l.sku === sku)?.issue === 'INSUFFICIENT_STOCK') {
            await putItem(cart.id, sku, already);
            throw new StoreError(409, 'conflict', 'insufficient stock');
        }
        return null;
    }, 'No quedan más unidades, o tienes un pago en curso.');
    revalidatePath('/', 'layout');
    return result;
}

export async function setQuantity(sku: string, quantity: number): Promise<Result<null>> {
    const result = await attempt(async () => {
        const cart = await currentCart();
        if (cart) await putItem(cart.id, sku, quantity);
        return null;
    }, 'No quedan más unidades, o tienes un pago en curso.');
    revalidatePath('/', 'layout');
    return result;
}

export async function quote(input: QuoteInput): Promise<Result<Quote>> {
    return attempt(async () => {
        const cart = await currentCart();
        if (!cart) throw new StoreError(409, 'conflict', 'no cart');
        return getQuote(cart.id, input);
    }, 'Tu carrito cambió. Vuelve al carrito y revísalo.');
}

/** `unknown` = no se sabe si llegó a cobrarse: hay que repetir con la misma clave, que nunca cobra dos veces. */
export async function pay(input: PayInput): Promise<Result<Checkout> & { unknown?: boolean }> {
    let unknown = false;
    const result = await attempt(async () => {
        // El id y no el carrito: si se repite un pago que sí se completó, el carrito ya está cerrado y la clave devuelve esa misma compra.
        const id = await cartId();
        if (!id) throw new StoreError(409, 'conflict', 'no cart');
        try {
            return await payCart(id, input);
        } catch (e) {
            unknown = !(e instanceof StoreError) || e.status >= 500;
            throw e;
        }
    }, 'Algún producto se agotó o tu carrito cambió. Vuelve al carrito y revísalo.');
    if (result.ok && result.value.status === 'COMPLETED') { await forgetCart(); revalidatePath('/', 'layout'); }
    return { ...result, unknown };
}
