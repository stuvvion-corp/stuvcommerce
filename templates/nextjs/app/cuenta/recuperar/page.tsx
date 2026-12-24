import type { Metadata } from 'next';
import { RecoverForm } from '@/components/account-forms';

export const metadata: Metadata = { title: 'Recuperar contraseña', robots: { index: false } };

export default function RecoverPage() {
    return (
        <>
            <h1>Recuperar contraseña</h1>
            <div className="account"><RecoverForm /></div>
        </>
    );
}
