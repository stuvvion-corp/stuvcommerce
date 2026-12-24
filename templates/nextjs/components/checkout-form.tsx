'use client';

import { useRouter } from 'next/navigation';
import { useEffect, useRef, useState } from 'react';
import { pay, quote as askQuote } from '@/app/actions';
import { formatPrice } from '@/lib/format';
import { tokenizeCard } from '@/lib/nuvei';
import type { Billing, CartLine, PaymentConfig, Quote } from '@/lib/types';

const DISCOUNT_ISSUES: Record<string, string> = {
    UNKNOWN: 'Ese código no existe.', NOT_ACTIVE: 'Ese código todavía no se puede usar.', EXPIRED: 'Ese código ya venció.', BELOW_MINIMUM: 'Tu compra no llega al mínimo de ese código.',
    USED_UP: 'Ese código ya se agotó.', ALREADY_USED: 'Ya usaste ese código.', CURRENCY_MISMATCH: 'Ese código es para otra moneda.',
};
const GIFT_CARD_ISSUES: Record<string, string> = {
    UNKNOWN: 'Esa tarjeta regalo no existe.', INACTIVE: 'Esa tarjeta regalo está desactivada.', EXPIRED: 'Esa tarjeta regalo ya venció.', EMPTY: 'Esa tarjeta regalo no tiene saldo.', CURRENCY_MISMATCH: 'Esa tarjeta es de otra moneda.',
};
const FAILURES: Record<string, string> = { payment_declined: 'Tu banco rechazó el pago. Prueba con otra tarjeta.', out_of_stock: 'Alguien compró la última unidad. Vuelve al carrito y revísalo.' };

type Props = { lines: CartLine[]; initial: Quote; payment: PaymentConfig; countries: string[]; locale: string; email?: string };

export function CheckoutForm({ lines, initial, payment, countries, locale, email: accountEmail = '' }: Props) {
    const router = useRouter();
    const [quote, setQuote] = useState(initial);
    const [email, setEmail] = useState(accountEmail);
    const [address, setAddress] = useState({ recipient: '', line1: '', city: '', postalCode: '', country: countries[0] ?? 'EC' });
    const [rate, setRate] = useState<string>();
    const [code, setCode] = useState('');
    const [applied, setApplied] = useState<string>();
    const [giftCode, setGiftCode] = useState('');
    const [gift, setGift] = useState<string>();
    const [onAccount, setOnAccount] = useState(false);
    const [card, setCard] = useState({ number: '', holder: '', expiry: '', cvc: '' });
    const [wantsInvoice, setWantsInvoice] = useState(false);
    const [billing, setBilling] = useState<Billing>({ idType: 'CEDULA', idNumber: '', name: '', address: '' });
    const [quoting, setQuoting] = useState(false);
    const [paying, setPaying] = useState(false);
    const [error, setError] = useState<string | null>(null);
    /** Un intento cuya respuesta se perdió se repite tal cual: con la misma clave nunca se cobra dos veces. */
    const unanswered = useRef<Parameters<typeof pay>[0] | null>(null);

    const { country } = address;
    const city = address.city.trim();
    useEffect(() => {
        let current = true;
        setQuoting(true);
        const timer = setTimeout(async () => {
            const r = await askQuote({ country, city: city || undefined, shippingRateId: rate, discountCode: applied, giftCardCode: gift, customerEmail: email.includes('@') ? email.trim() : undefined }).catch(() => null);
            if (!current) return;
            setQuoting(false);
            if (!r?.ok) return setError(r?.error ?? 'No hay conexión. Inténtalo otra vez.');
            setQuote(r.value); setError(null);
            if (r.value.shippingRequired && !r.value.shipping) setRate([...r.value.shippingOptions].sort((a, b) => a.priceCents - b.priceCents)[0]?.id);
        }, 400);
        return () => { current = false; clearTimeout(timer); };
        // El correo solo influye en los códigos de un uso por persona.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [country, city, rate, applied, gift, applied ? email : '']);

    const money = (cents: number) => formatPrice(cents, quote.currency, locale);
    const free = quote.totalCents === 0;
    const due = quote.amountDueCents;
    /** Cliente de empresa con cupo suficiente para lo que falta. */
    const canCredit = due > 0 && quote.creditAvailableCents != null && quote.creditAvailableCents >= due;
    const credit = onAccount && canCredit;
    const needsCard = due > 0 && !credit;
    const sandbox = payment.provider === 'sandbox';
    /** Sobre el límite del SRI no se puede facturar a consumidor final. */
    const withBilling = !!quote.invoiceOffered && (wantsInvoice || !!quote.billingRequired);
    const noShipping = quote.shippingRequired && city !== '' && !quoting && quote.shippingOptions.length === 0;
    /** Otro destino puede tener otras formas de envío: se vuelve a elegir la más barata. */
    function change(next: Partial<typeof address>) {
        setAddress({ ...address, ...next });
        if (next.city !== undefined || next.country !== undefined) setRate(undefined);
    }
    const field = (name: 'recipient' | 'line1' | 'city' | 'postalCode') => ({ value: address[name], onChange: (e: { target: { value: string } }) => change({ [name]: e.target.value }), required: true, maxLength: 200 });

    async function submit() {
        setPaying(true); setError(null);
        try {
            let input = unanswered.current;
            if (!input) {
                const customerEmail = email.trim().toLowerCase();
                const paymentToken = !needsCard ? '' : sandbox ? 'tok_ok' : await tokenizeCard(payment, customerEmail, card);
                input = { key: crypto.randomUUID(), customerEmail, address: { ...address, city }, paymentToken, expectedTotalCents: quote.totalCents, shippingRateId: quote.shipping?.id, discountCode: (!quote.discountIssue && quote.discountCode) || undefined, giftCardCode: quote.giftCardCents ? gift : undefined, onAccount: credit || undefined,
                    billing: withBilling ? { ...billing, idNumber: billing.idNumber.trim(), name: billing.name.trim(), address: billing.address?.trim() || undefined } : undefined };
            }
            unanswered.current = input;
            const result = await pay(input);
            if (!result.unknown) unanswered.current = null;
            if (!result.ok) return setError(result.unknown ? 'No sabemos si el pago llegó a la tienda. Pulsa otra vez: no se te cobrará dos veces.' : result.error);
            const { status, failureReason, id } = result.value;
            if (status === 'FAILED') return setError(FAILURES[(failureReason ?? '').split(':')[0]] ?? 'No pudimos completar la compra. No se te cobró nada.');
            router.push(`/pedido/${id}`);
        } catch (e) {
            setError(unanswered.current ? 'Se cortó la conexión. Pulsa otra vez: no se te cobrará dos veces.' : e instanceof Error ? e.message : 'No se pudo pagar.');
        } finally {
            setPaying(false);
        }
    }

    return (
        <form className="checkout" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
            <div>
                <h1>Pagar</h1>
                <fieldset disabled={paying}>
                    <legend>Tus datos</legend>
                    <label>Correo <input type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} required maxLength={254} /></label>
                    <label>Nombre de quien recibe <input autoComplete="name" {...field('recipient')} /></label>
                    <label>Dirección <input autoComplete="street-address" {...field('line1')} /></label>
                    <div className="pair">
                        <label>Ciudad <input autoComplete="address-level2" {...field('city')} /></label>
                        <label>Código postal <input autoComplete="postal-code" inputMode="numeric" {...field('postalCode')} /></label>
                    </div>
                    {countries.length > 1 && (
                        <label>País <select autoComplete="country" value={country} onChange={(e) => change({ country: e.target.value })}>
                            {countries.map((c) => <option key={c} value={c}>{new Intl.DisplayNames([locale], { type: 'region' }).of(c)}</option>)}
                        </select></label>
                    )}
                </fieldset>

                {quote.shippingRequired && (
                    <fieldset disabled={paying}>
                        <legend>Envío</legend>
                        {!city && <p className="muted">Escribe tu ciudad para ver las formas de envío.</p>}
                        {noShipping && <p className="error">Todavía no enviamos a esa ciudad.</p>}
                        {city && quote.shippingOptions.map((o) => (
                            <label key={o.id} className="option">
                                <input type="radio" name="shipping" checked={quote.shipping?.id === o.id} onChange={() => setRate(o.id)} />
                                <span>{o.name}{o.minDays != null && <small className="muted"> {o.maxDays && o.maxDays !== o.minDays ? `${o.minDays} a ${o.maxDays} días` : o.minDays === 1 ? '1 día' : `${o.minDays} días`}</small>}</span>
                                <strong>{o.priceCents ? money(o.priceCents) : 'Gratis'}</strong>
                            </label>
                        ))}
                    </fieldset>
                )}

                {quote.invoiceOffered && !free && (
                    <fieldset disabled={paying}>
                        <legend>Factura</legend>
                        {quote.billingRequired ? <p className="muted">Por el valor de tu compra la factura necesita tu identificación.</p> : (
                            <label className="option"><input type="checkbox" checked={wantsInvoice} onChange={(e) => setWantsInvoice(e.target.checked)} /><span>Quiero la factura con mis datos</span></label>
                        )}
                        {withBilling ? (
                            <>
                                <div className="pair">
                                    <label>Documento <select value={billing.idType} onChange={(e) => setBilling({ ...billing, idType: e.target.value as Billing['idType'] })}>
                                        <option value="CEDULA">Cédula</option><option value="RUC">RUC</option><option value="PASSPORT">Pasaporte</option>
                                    </select></label>
                                    <label>Número <input value={billing.idNumber} onChange={(e) => setBilling({ ...billing, idNumber: e.target.value })} required inputMode={billing.idType === 'PASSPORT' ? 'text' : 'numeric'}
                                        pattern={billing.idType === 'CEDULA' ? '[0-9]{10}' : billing.idType === 'RUC' ? '[0-9]{13}' : '[A-Za-z0-9\\-]{3,20}'}
                                        title={billing.idType === 'CEDULA' ? '10 dígitos' : billing.idType === 'RUC' ? '13 dígitos' : 'De 3 a 20 letras o números'} maxLength={20} /></label>
                                </div>
                                <label>Nombre o razón social <input autoComplete="name" value={billing.name} onChange={(e) => setBilling({ ...billing, name: e.target.value })} required maxLength={300} /></label>
                                <label>Dirección de facturación (opcional) <input value={billing.address} onChange={(e) => setBilling({ ...billing, address: e.target.value })} maxLength={300} /></label>
                            </>
                        ) : <p className="muted">Sin tus datos se emite a consumidor final.</p>}
                        <p className="muted">La factura electrónica llega a tu correo.</p>
                    </fieldset>
                )}

                {canCredit && (
                    <fieldset disabled={paying}>
                        <legend>Forma de pago</legend>
                        <label className="option"><input type="checkbox" checked={onAccount} onChange={(e) => setOnAccount(e.target.checked)} /><span>Comprar a crédito y pagar en {quote.creditDays} días</span></label>
                    </fieldset>
                )}

                {needsCard && (
                    <fieldset disabled={paying}>
                        <legend>Tarjeta</legend>
                        {sandbox ? <p className="notice">Tienda en modo de prueba: no se cobra nada.</p> : (
                            <>
                                <label>Número <input inputMode="numeric" autoComplete="cc-number" value={card.number} onChange={(e) => setCard({ ...card, number: e.target.value })} required maxLength={23} /></label>
                                <label>Nombre en la tarjeta <input autoComplete="cc-name" value={card.holder} onChange={(e) => setCard({ ...card, holder: e.target.value })} required maxLength={80} /></label>
                                <div className="pair">
                                    <label>Vence (MM/AA) <input inputMode="numeric" autoComplete="cc-exp" placeholder="MM/AA" value={card.expiry} onChange={(e) => setCard({ ...card, expiry: e.target.value })} required maxLength={7} /></label>
                                    <label>Código de seguridad <input inputMode="numeric" autoComplete="cc-csc" value={card.cvc} onChange={(e) => setCard({ ...card, cvc: e.target.value })} required maxLength={4} /></label>
                                </div>
                                <p className="muted">Los datos de tu tarjeta van directo a la pasarela de pago. Esta tienda no los ve ni los guarda.</p>
                            </>
                        )}
                    </fieldset>
                )}
            </div>

            <aside>
                <h2>Tu compra</h2>
                <ul>{lines.map((l) => <li key={l.sku}><span>{l.quantity} × {l.name}</span><span>{money(l.lineCents)}</span></li>)}</ul>
                <div className="code">
                    <label>Código de descuento <input value={code} onChange={(e) => setCode(e.target.value)} maxLength={40} autoCapitalize="characters" /></label>
                    <button type="button" className="quiet" disabled={paying || quoting} onClick={() => setApplied(code.trim() || undefined)}>Aplicar</button>
                </div>
                {applied && quote.discountIssue && <p className="error">{DISCOUNT_ISSUES[quote.discountIssue] ?? 'Ese código no se puede usar en esta compra.'}</p>}
                <div className="code">
                    <label>Tarjeta regalo <input value={giftCode} onChange={(e) => setGiftCode(e.target.value)} maxLength={40} autoCapitalize="characters" /></label>
                    <button type="button" className="quiet" disabled={paying || quoting} onClick={() => setGift(giftCode.trim() || undefined)}>Aplicar</button>
                </div>
                {gift && quote.giftCardIssue && <p className="error">{GIFT_CARD_ISSUES[quote.giftCardIssue] ?? 'Esa tarjeta no se puede usar.'}</p>}
                <dl aria-busy={quoting}>
                    <div><dt>Subtotal</dt><dd>{money(quote.subtotalCents)}</dd></div>
                    {quote.tradeDiscountPercent > 0 && <div><dt>Descuento de empresa {quote.tradeDiscountPercent} %</dt><dd>−{money(quote.discountCents)}</dd></div>}
                    {quote.discountCode && !quote.discountIssue && <div><dt>Descuento {quote.discountCode}</dt><dd>{quote.discountCents ? `−${money(quote.discountCents)}` : 'Envío gratis'}</dd></div>}
                    {quote.shipping && <div><dt>Envío</dt><dd>{quote.shipping.priceCents ? money(quote.shipping.priceCents) : 'Gratis'}</dd></div>}
                    <div className="total"><dt>Total</dt><dd>{money(quote.totalCents)}</dd></div>
                    {quote.giftCardCents > 0 && <><div><dt>Tarjeta regalo</dt><dd>−{money(quote.giftCardCents)}</dd></div><div className="total"><dt>Por pagar</dt><dd>{money(due)}</dd></div></>}
                </dl>
                {error && <p role="alert" className="error">{error}</p>}
                <button disabled={paying || quoting || noShipping || (quote.shippingRequired && !quote.shipping)}>{paying ? 'Procesando…' : credit ? 'Confirmar pedido a crédito' : due ? `Pagar ${money(due)}` : 'Confirmar pedido'}</button>
            </aside>
        </form>
    );
}
