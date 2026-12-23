'use client';

export default function ErrorPage({ reset }: { reset: () => void }) {
    return <div className="empty"><h1>La tienda no responde</h1><p>Tu carrito se conserva. Inténtalo en un momento.</p><button onClick={reset}>Volver a intentar</button></div>;
}
