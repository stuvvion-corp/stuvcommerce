import type { Metadata } from 'next';
import { RegisterForm, SignInForm } from '@/components/account-forms';

export const metadata: Metadata = { title: 'Entrar', robots: { index: false } };

export default function SignInPage() {
    return (
        <>
            <h1>Tu cuenta</h1>
            <div className="account"><SignInForm /><RegisterForm /></div>
        </>
    );
}
