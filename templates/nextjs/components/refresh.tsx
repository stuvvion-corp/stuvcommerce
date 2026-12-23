'use client';

import { useRouter } from 'next/navigation';
import { useEffect } from 'react';

/** Vuelve a pedir la página mientras el pago está en curso. */
export function Refresh() {
    const router = useRouter();
    useEffect(() => { const timer = setInterval(() => router.refresh(), 3000); return () => clearInterval(timer); }, [router]);
    return null;
}
