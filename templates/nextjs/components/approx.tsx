import { displayCurrency } from '@/lib/currency';
import { formatPrice } from '@/lib/format';

/** «≈ 9,20 €» junto al precio real, si el visitante eligió otra moneda. */
export async function Approx({ cents, locale }: { cents: number; locale: string }) {
    const display = await displayCurrency();
    return display ? <small className="muted"> ≈ {formatPrice(Math.round(cents * display.rate), display.currency, locale)}</small> : null;
}
