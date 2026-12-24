import 'server-only';
import { cookies } from 'next/headers';

/** Sesión del comprador: el token solo lo ve el servidor. */
const COOKIE = 'cliente';

export const customerToken = async () => (await cookies()).get(COOKIE)?.value;

export async function rememberCustomer(token: string, expiresAt: string) {
    (await cookies()).set(COOKIE, token, { httpOnly: true, sameSite: 'lax', secure: process.env.NODE_ENV === 'production', path: '/', expires: new Date(expiresAt) });
}
export async function forgetCustomer() { (await cookies()).delete(COOKIE); }
