/** `1250` y `USD` → `$12,50`. */
export const formatPrice = (cents: number, currency: string, locale = 'es-EC') => new Intl.NumberFormat(locale, { style: 'currency', currency }).format(cents / 100);
