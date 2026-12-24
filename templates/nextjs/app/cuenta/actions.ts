'use server';

import { revalidatePath } from 'next/cache';
import { redirect } from 'next/navigation';
import { cartId, forgetCart, rememberCart } from '@/lib/cart';
import { forgetCustomer, rememberCustomer } from '@/lib/session';
import * as store from '@/lib/store';
import type { CustomerSession } from '@/lib/types';

export type FormState = { error?: string; codeSentTo?: string };

const text = (form: FormData, name: string) => String(form.get(name) ?? '').trim();

function message(e: unknown, byStatus: Record<number, string>): FormState {
    if (e instanceof store.StoreError && byStatus[e.status]) return { error: byStatus[e.status] };
    console.error('StuvCommerce:', e);
    return { error: 'La tienda no responde. Inténtalo en un momento.' };
}

/** Guarda la sesión y le pasa a la cuenta el carrito de esta visita (o recupera el que dejó en otro dispositivo). */
async function enter(session: CustomerSession) {
    await rememberCustomer(session.token, session.expiresAt);
    const id = await cartId();
    try {
        const cart = id ? await store.claimCart(id) : await store.openCart((await store.getStore()).currency);
        await rememberCart(cart.id);
    } catch (e) {
        // Carrito ya comprado, ajeno o con un pago en curso: la sesión entra igual.
        if (!(e instanceof store.StoreError)) throw e;
        if (e.status === 404) await forgetCart();
    }
    revalidatePath('/', 'layout');
}

export async function signIn(_: FormState, form: FormData): Promise<FormState> {
    try {
        await enter(await store.signIn(text(form, 'email'), String(form.get('password') ?? '')));
    } catch (e) {
        return message(e, { 400: 'Revisa el correo y la contraseña.', 401: 'El correo o la contraseña no coinciden. Tras varios intentos hay que esperar unos minutos.' });
    }
    redirect('/cuenta');
}

export async function register(_: FormState, form: FormData): Promise<FormState> {
    try {
        await enter(await store.register({ email: text(form, 'email'), name: text(form, 'name'), password: String(form.get('password') ?? ''), cartReminders: form.has('cartReminders') }));
    } catch (e) {
        return message(e, { 400: 'Revisa los datos. La contraseña necesita al menos 10 caracteres.', 409: 'Ese correo ya tiene cuenta. Entra o recupera la contraseña.' });
    }
    redirect('/cuenta');
}

export async function askCode(_: FormState, form: FormData): Promise<FormState> {
    const email = text(form, 'email');
    try {
        await store.requestPasswordReset(email);
    } catch (e) {
        return message(e, { 400: 'Revisa el correo.', 503: 'Esta tienda no puede enviar correos. Escríbele para recuperar tu cuenta.' });
    }
    return { codeSentTo: email };
}

export async function changePassword(state: FormState, form: FormData): Promise<FormState> {
    try {
        await enter(await store.resetPassword(state.codeSentTo ?? '', text(form, 'code'), String(form.get('password') ?? '')));
    } catch (e) {
        return { ...state, ...message(e, { 400: 'El código no sirve o venció, o la contraseña tiene menos de 10 caracteres.' }) };
    }
    redirect('/cuenta');
}

export async function signOut() {
    await store.signOut().catch((e) => console.error('StuvCommerce:', e));
    await forgetCustomer();
    await forgetCart();
    revalidatePath('/', 'layout');
    redirect('/');
}

export async function saveReminders(form: FormData) {
    await store.setCartReminders(form.has('cartReminders'));
    revalidatePath('/cuenta');
}
