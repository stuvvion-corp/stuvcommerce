'use client';

import Link from 'next/link';
import { useState, useTransition } from 'react';
import { setQuantity } from '@/app/actions';
import { formatPrice } from '@/lib/format';
import type { CartLine } from '@/lib/types';

const ISSUES = { UNAVAILABLE: 'Ya no está a la venta. Quítalo para continuar.', CURRENCY_MISMATCH: 'Se vende en otra moneda. Quítalo para continuar.', INSUFFICIENT_STOCK: 'No quedan tantas unidades. Reduce la cantidad.' };

export function CartLines({ lines, currency, locale }: { lines: CartLine[]; currency: string; locale: string }) {
    const [error, setError] = useState<string | null>(null);
    const [pending, start] = useTransition();
    const change = (sku: string, quantity: number) => start(async () => { const r = await setQuantity(sku, quantity); setError(r.ok ? null : r.error); });
    return (
        <>
            <ul className="cart-lines" aria-busy={pending}>
                {lines.map((l) => (
                    <li key={l.sku}>
                        {l.imageUrl ? <img src={l.imageUrl} alt="" /> : <span className="no-photo" aria-hidden>{(l.name ?? l.sku).slice(0, 1)}</span>}
                        <div>
                            {l.slug ? <Link href={`/producto/${l.slug}`}>{l.name}</Link> : l.name ?? l.sku}
                            <p className="muted">{formatPrice(l.unitCents, currency, locale)}</p>
                            {l.issue && <p className="error">{ISSUES[l.issue]}</p>}
                            <div className="stepper">
                                <button className="quiet" disabled={pending} aria-label={`Quitar una unidad de ${l.name}`} onClick={() => change(l.sku, l.quantity - 1)}>−</button>
                                <span>{l.quantity}</span>
                                <button className="quiet" disabled={pending} aria-label={`Añadir una unidad de ${l.name}`} onClick={() => change(l.sku, l.quantity + 1)}>+</button>
                                <button className="quiet" disabled={pending} onClick={() => change(l.sku, 0)}>Quitar</button>
                            </div>
                        </div>
                        <strong>{formatPrice(l.lineCents, currency, locale)}</strong>
                    </li>
                ))}
            </ul>
            {error && <p role="alert" className="error">{error}</p>}
        </>
    );
}
