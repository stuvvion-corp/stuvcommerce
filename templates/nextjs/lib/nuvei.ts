import type { PaymentConfig } from './types';

/**
 * Tokeniza la tarjeta con el SDK de Paymentez (Nuvei Ecuador). El número viaja directo del navegador a la pasarela; la tienda solo recibe el token.
 * El correo del comprador es el `user.id`: tiene que ser el mismo con el que se paga o la pasarela rechaza el token.
 */
type Reply = { card?: { status?: string; token?: string } };
type Sdk = {
    init(environment: string, code: string, key: string): void;
    addCard(userId: string, email: string, card: unknown, ok: (r: Reply) => void, fail: (e: unknown) => void): void;
};
type SdkWindow = Window & { Payment?: Sdk; jQuery?: unknown; $?: unknown };

const SDK_URL = 'https://cdn.paymentez.com/ccapi/sdk/payment_stable.min.js';
let loading: Promise<Sdk> | null = null;

function load(config: PaymentConfig): Promise<Sdk> {
    loading ??= (async () => {
        const w = window as SdkWindow;
        w.jQuery ??= w.$ = (await import('jquery')).default;   // el SDK lo necesita global
        await new Promise<void>((resolve, reject) => {
            const script = Object.assign(document.createElement('script'), { src: SDK_URL, charset: 'UTF-8', onload: () => resolve(), onerror: () => reject(new Error('No se pudo cargar el formulario de pago. Revisa tu conexión.')) });
            document.head.appendChild(script);
        });
        if (!w.Payment) throw new Error('El formulario de pago no está disponible.');
        w.Payment.init(config.environment ?? 'stg', config.clientAppCode ?? '', config.clientAppKey ?? '');
        return w.Payment;
    })().catch((e) => { loading = null; throw e; });
    return loading;
}

export async function tokenizeCard(config: PaymentConfig, email: string, card: { number: string; holder: string; expiry: string; cvc: string }): Promise<string> {
    const expiry = /^\s*(\d{1,2})\s*\/?\s*(?:20)?(\d{2})\s*$/.exec(card.expiry);
    const month = Number(expiry?.[1]);
    if (!expiry || month < 1 || month > 12) throw new Error('La fecha de vencimiento no es válida. Escríbela como MM/AA.');
    const sdk = await load(config);
    return new Promise((resolve, reject) => sdk.addCard(
        email, email,
        { card: { number: card.number.replace(/\D/g, ''), holder_name: card.holder.trim(), expiry_month: month, expiry_year: 2000 + Number(expiry[2]), cvc: card.cvc.trim() } },
        ({ card: saved }) => {
            if (saved?.status === 'valid' && saved.token) resolve(saved.token);
            else reject(new Error(saved?.status === 'review' ? 'Tu banco pide una verificación que esta tienda no admite. Usa otra tarjeta.' : 'Tu banco no aceptó la tarjeta. Revisa los datos o usa otra.'));
        },
        () => reject(new Error('No se pudo comprobar la tarjeta. Revisa los datos.')),
    ));
}
