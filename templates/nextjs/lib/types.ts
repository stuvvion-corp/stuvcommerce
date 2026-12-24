export type Image = { url: string; alt: string | null };
/** `displayRates`: unidades de cada moneda por una de `currency`, solo para orientar. Se cobra en `currency`. */
export type StoreInfo = { name: string; currency: string; locale: string; displayRates?: Record<string, number> };
export type Product = {
    id: string; slug: string; name: string; brand: string | null; currency: string; priceCents: number; maxPriceCents: number; compareAtCents: number | null;
    image: Image | null; variantCount: number; available: boolean; sku: string | null;
};
export type ProductPage = { items: Product[]; nextPage: number | null };
export type Variant = { sku: string; title: string; priceCents: number; compareAtCents: number | null; optionValues: string[]; imageUrl: string | null; available: number };
export type ProductDetail = {
    id: string; slug: string; name: string; description: string; brand: string | null; currency: string; options: { name: string; values: string[] }[];
    variants: Variant[]; images: Image[]; categoryIds: string[]; seoTitle: string | null; seoDescription: string | null; updatedAt: string;
};
export type Category = { id: string; parentId: string | null; slug: string; name: string; description: string; imageUrl: string | null; position: number };
export type CartLine = {
    sku: string; name: string | null; slug: string | null; imageUrl: string | null; quantity: number; unitCents: number; lineCents: number;
    issue: 'UNAVAILABLE' | 'CURRENCY_MISMATCH' | 'INSUFFICIENT_STOCK' | null;
};
export type Cart = { id: string; status: string; currency: string; lines: CartLine[]; itemCount: number; subtotalCents: number; readyForCheckout: boolean };
export type ShippingOption = { id: string; name: string; priceCents: number; minDays: number | null; maxDays: number | null };
export type Quote = {
    currency: string; subtotalCents: number; discountCents: number; discountCode: string | null; discountIssue: string | null; shippingRequired: boolean;
    shippingOptions: ShippingOption[]; shipping: ShippingOption | null; totalCents: number; invoiceOffered?: boolean; billingRequired?: boolean;
    giftCardCents: number; giftCardIssue: string | null; amountDueCents: number; tradeDiscountPercent: number; creditAvailableCents: number | null; creditDays: number;
};
export type Billing = { idType: 'CEDULA' | 'RUC' | 'PASSPORT'; idNumber: string; name: string; address?: string };
export type Checkout = { id: string; status: 'PROCESSING' | 'ROLLING_BACK' | 'COMPLETED' | 'FAILED' | 'UNDER_REVIEW'; failureReason: string | null; orderId: string | null; totalCents: number | null; currency: string | null };
export type PaymentConfig = { provider: string; environment: 'stg' | 'prod' | null; clientAppCode: string | null; clientAppKey: string | null };
export type Address = { recipient: string; line1: string; city: string; postalCode: string; country: string };
export type QuoteInput = { country?: string; city?: string; shippingRateId?: string; discountCode?: string; customerEmail?: string; giftCardCode?: string };
export type PayInput = { key: string; customerEmail: string; address: Address; paymentToken: string; expectedTotalCents: number; shippingRateId?: string; discountCode?: string; billing?: Billing; giftCardCode?: string; onAccount?: boolean };
export type Customer = { id: string; email: string; name: string; cartReminders: boolean };
export type CustomerSession = { customer: Customer; token: string; expiresAt: string };
export type Order = {
    id: string; status: 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'REFUNDED'; currency: string; totalCents: number; createdAt: string; lines: { sku: string; name: string; quantity: number }[];
    shipment: (Address & { status: 'CREATED' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED'; carrier: string | null; tracking: string | null; trackingUrl: string | null }) | null;
};
export type OrderPage = { items: Order[]; nextBefore: string | null };
