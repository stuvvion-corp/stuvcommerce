import 'server-only';
import { cookies } from 'next/headers';
import { getStore } from './store';

export const CURRENCY_COOKIE = 'moneda';

/** Moneda elegida para mostrar precios orientativos; null = la de la tienda. */
export async function displayCurrency(): Promise<{ currency: string; rate: number } | null> {
    const chosen = (await cookies()).get(CURRENCY_COOKIE)?.value;
    const rate = chosen ? (await getStore()).displayRates?.[chosen] : undefined;
    return chosen && rate ? { currency: chosen, rate } : null;
}
