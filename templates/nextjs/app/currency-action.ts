'use server';

import { revalidatePath } from 'next/cache';
import { cookies } from 'next/headers';
import { CURRENCY_COOKIE } from '@/lib/currency';

export async function chooseCurrency(form: FormData) {
    const value = String(form.get('moneda') ?? '');
    const jar = await cookies();
    if (/^[A-Z]{3}$/.test(value)) jar.set(CURRENCY_COOKIE, value, { maxAge: 60 * 60 * 24 * 365, sameSite: 'lax', path: '/' });
    else jar.delete(CURRENCY_COOKIE);
    revalidatePath('/', 'layout');
}
