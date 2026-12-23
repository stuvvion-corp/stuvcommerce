import Link from 'next/link';

export default function NotFound() {
    return <div className="empty"><h1>No encontramos esta página</h1><p>Puede que el producto ya no esté a la venta.</p><Link href="/" className="button">Ver productos</Link></div>;
}
