'use client';

import Link from 'next/link';
import { useState, useTransition } from 'react';
import { addToCart } from '@/app/actions';
import { formatPrice } from '@/lib/format';
import type { ProductDetail } from '@/lib/types';

export function ProductBuyer({ product, locale }: { product: ProductDetail; locale: string }) {
    const first = product.variants.find((v) => v.available > 0) ?? product.variants[0];
    const [values, setValues] = useState(first?.optionValues ?? []);
    const [quantity, setQuantity] = useState(1);
    const [photo, setPhoto] = useState<string | null>(null);
    const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);
    const [pending, start] = useTransition();

    const variant = product.variants.find((v) => v.optionValues.every((value, i) => value === values[i]));
    const available = variant?.available ?? 0;
    const shown = photo ?? variant?.imageUrl ?? product.images[0]?.url;

    function choose(option: number, value: string) {
        const next = values.map((v, i) => (i === option ? value : v));
        // Si esa combinación no se vende, se pasa a otra que sí tenga el valor elegido.
        const exact = product.variants.find((v) => v.optionValues.every((x, i) => x === next[i]));
        setValues((exact ?? product.variants.find((v) => v.optionValues[option] === value))?.optionValues ?? next);
        setPhoto(null); setQuantity(1); setMessage(null);
    }

    return (
        <article className="product">
            <div className="gallery">
                {shown ? <img src={shown} alt={product.images.find((i) => i.url === shown)?.alt ?? product.name} /> : <span className="no-photo" aria-hidden>{product.name.slice(0, 1)}</span>}
                {product.images.length > 1 && (
                    <div className="thumbs">{product.images.map((i, n) => <button key={i.url} aria-label={`Foto ${n + 1}`} aria-pressed={shown === i.url} onClick={() => setPhoto(i.url)}><img src={i.url} alt="" /></button>)}</div>
                )}
            </div>
            <div>
                {product.brand && <p className="muted">{product.brand}</p>}
                <h1>{product.name}</h1>
                {variant && <p className="price">{formatPrice(variant.priceCents, product.currency, locale)} {variant.compareAtCents && <s>{formatPrice(variant.compareAtCents, product.currency, locale)}</s>}</p>}
                {product.options.map((o, i) => (
                    <fieldset key={o.name}>
                        <legend>{o.name}</legend>
                        <div className="chips">{o.values.map((v) => <label key={v}><input type="radio" name={o.name} checked={values[i] === v} onChange={() => choose(i, v)} /><span>{v}</span></label>)}</div>
                    </fieldset>
                ))}
                <form className="buy" action={() => start(async () => {
                    if (!variant) return;
                    const result = await addToCart(variant.sku, quantity);
                    setMessage(result.ok ? { ok: true, text: 'Añadido al carrito.' } : { ok: false, text: result.error });
                })}>
                    <label>Cantidad <input type="number" min={1} max={Math.max(1, available)} value={quantity} onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))} /></label>
                    <button disabled={pending || available === 0}>{available === 0 ? 'Agotado' : pending ? 'Añadiendo…' : 'Añadir al carrito'}</button>
                </form>
                {available > 0 && available < 5 && <p className="muted">{available === 1 ? 'Queda 1 unidad.' : `Quedan ${available} unidades.`}</p>}
                <p role="status" className={message?.ok === false ? 'error' : undefined}>{message?.text} {message?.ok && <Link href="/carrito">Ver el carrito</Link>}</p>
                {product.description && <div className="description">{product.description}</div>}
            </div>
        </article>
    );
}
