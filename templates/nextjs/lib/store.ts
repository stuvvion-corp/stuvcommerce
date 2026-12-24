import 'server-only';
import { cache } from 'react';
import { customerToken } from './session';
import type { Cart, Category, Checkout, Customer, CustomerSession, OrderPage, PayInput, PaymentConfig, ProductDetail, ProductPage, Quote, QuoteInput, StoreInfo } from './types';

/** API de tienda de StuvCommerce. Se llama siempre desde el servidor: así no hace falta autorizar el dominio en CORS. */
export class StoreError extends Error {
    constructor(readonly status: number, readonly code: string, message: string) { super(message); }
}

/** `buyer`: envía la sesión del comprador si la hay; el carrito de una cuenta solo responde con ella. */
type Options = { method?: string; body?: unknown; headers?: Record<string, string>; revalidate?: number; buyer?: boolean };

async function call<T>(path: string, { method = 'GET', body, headers, revalidate, buyer }: Options = {}): Promise<T> {
    const key = process.env.STUVCOMMERCE_STORE_KEY;
    if (!key) throw new Error('Falta STUVCOMMERCE_STORE_KEY: copia .env.example a .env.local');
    const token = buyer ? await customerToken() : undefined;
    const response = await fetch(`${(process.env.STUVCOMMERCE_URL ?? 'https://shop.stuvvion.com').replace(/\/+$/, '')}/store/v1${path}`, {
        method, body: body === undefined ? undefined : JSON.stringify(body), headers: { 'X-Store-Key': key, 'Content-Type': 'application/json', ...(token ? { 'X-Customer-Token': token } : {}), ...headers },
        ...(revalidate === undefined ? { cache: 'no-store' } : { next: { revalidate } }),
    });
    // 422 es una compra que falló y se revirtió: trae su estado, no un error.
    if (response.ok || (response.status === 422 && path.endsWith('/checkout'))) {
        // 202 y 204 no traen cuerpo.
        const text = await response.text();
        return (text ? JSON.parse(text) : null) as T;
    }
    const error = (await response.json().catch(() => ({}))) as { code?: string; message?: string };
    throw new StoreError(response.status, error.code ?? 'http_error', error.message ?? `HTTP ${response.status}`);
}

const orNull = <T>(request: Promise<T>) => request.catch((e) => { if (e instanceof StoreError && e.status === 404) return null; throw e; });

const CATALOG = { revalidate: 60 };

export const getStore = cache(async (): Promise<StoreInfo> =>
    (await orNull(call<StoreInfo>('/store', CATALOG))) ?? { name: process.env.STORE_NAME ?? 'Mi tienda', currency: process.env.STORE_CURRENCY ?? 'USD', locale: 'es-EC' });

export type ProductSearch = { query?: string; category?: string; sort?: string; page?: number; limit?: number };
export function getProducts({ query, category, sort, page, limit }: ProductSearch): Promise<ProductPage> {
    const params = new URLSearchParams();
    if (query) params.set('query', query);
    if (category) params.set('category', category);
    if (sort) params.set('sort', sort);
    params.set('page', String(page ?? 1));
    params.set('limit', String(limit ?? 24));
    return call(`/products?${params}`, CATALOG);
}
export const getProduct = cache((slug: string) => orNull(call<ProductDetail>(`/products/${encodeURIComponent(slug)}`, CATALOG)));
export const getCategories = cache(() => call<Category[]>('/categories', CATALOG));

export const openCart = (currency: string) => call<Cart>('/carts', { method: 'POST', body: { currency }, buyer: true });
export const getCart = (id: string) => orNull(call<Cart>(`/carts/${encodeURIComponent(id)}`, { buyer: true }));
export const putItem = (cart: string, sku: string, quantity: number) => call<Cart>(`/carts/${encodeURIComponent(cart)}/items/${encodeURIComponent(sku)}`, { method: 'PUT', body: { quantity }, buyer: true });
export const claimCart = (cart: string) => call<Cart>(`/carts/${encodeURIComponent(cart)}/claim`, { method: 'POST', buyer: true });
export const getQuote = (cart: string, input: QuoteInput) => call<Quote>(`/carts/${encodeURIComponent(cart)}/quote`, { method: 'POST', body: input, buyer: true });

export const register = (body: { email: string; name: string; password: string; cartReminders: boolean }) => call<CustomerSession>('/customers', { method: 'POST', body });
export const signIn = (email: string, password: string) => call<CustomerSession>('/customers/sessions', { method: 'POST', body: { email, password } });
export const signOut = () => call<null>('/customers/sessions', { method: 'DELETE', buyer: true });
export const requestPasswordReset = (email: string) => call<null>('/customers/password-resets', { method: 'POST', body: { email } });
export const resetPassword = (email: string, code: string, password: string) => call<CustomerSession>('/customers/password-resets/confirm', { method: 'POST', body: { email, code, password } });
export const getMe = () => call<Customer>('/customers/me', { buyer: true });
export const setCartReminders = (cartReminders: boolean) => call<Customer>('/customers/me', { method: 'PATCH', body: { cartReminders }, buyer: true });
export const getMyOrders = () => call<OrderPage>('/customers/me/orders?limit=20', { buyer: true });

/** null si la tienda aún no puede cobrar. */
export const getPaymentConfig = () => orNull(call<PaymentConfig>('/payment-config'));
export const payCart = (cart: string, { key, ...body }: PayInput) => call<Checkout>(`/carts/${encodeURIComponent(cart)}/checkout`, { method: 'POST', body, headers: { 'Idempotency-Key': key }, buyer: true });
export const getCheckout = (id: string) => orNull(call<Checkout>(`/checkouts/${encodeURIComponent(id)}`));
