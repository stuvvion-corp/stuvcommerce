'use client';

import Link from 'next/link';
import { useActionState } from 'react';
import { askCode, changePassword, register, signIn, type FormState } from '@/app/cuenta/actions';

const Failure = ({ state }: { state: FormState }) => state.error ? <p role="alert" className="error">{state.error}</p> : null;

export function SignInForm() {
    const [state, action, pending] = useActionState(signIn, {});
    return (
        <form action={action}>
            <h2>Entrar</h2>
            <label>Correo <input type="email" name="email" autoComplete="email" required maxLength={254} /></label>
            <label>Contraseña <input type="password" name="password" autoComplete="current-password" required maxLength={72} /></label>
            <Failure state={state} />
            <button disabled={pending}>Entrar</button>
            <p><Link href="/cuenta/recuperar">Olvidé mi contraseña</Link></p>
        </form>
    );
}

export function RegisterForm() {
    const [state, action, pending] = useActionState(register, {});
    return (
        <form action={action}>
            <h2>Crear cuenta</h2>
            <label>Nombre <input name="name" autoComplete="name" required maxLength={200} /></label>
            <label>Correo <input type="email" name="email" autoComplete="email" required maxLength={254} /></label>
            <label>Contraseña (mínimo 10 caracteres) <input type="password" name="password" autoComplete="new-password" required minLength={10} maxLength={72} /></label>
            <label className="option"><input type="checkbox" name="cartReminders" /><span>Avísame por correo si dejo productos en el carrito</span></label>
            <Failure state={state} />
            <button disabled={pending}>Crear cuenta</button>
        </form>
    );
}

export function RecoverForm() {
    const [sent, ask, asking] = useActionState(askCode, {});
    return sent.codeSentTo ? <NewPasswordForm email={sent.codeSentTo} /> : (
        <form action={ask}>
            <label>Correo <input type="email" name="email" autoComplete="email" required maxLength={254} /></label>
            <Failure state={sent} />
            <button disabled={asking}>Enviar código</button>
        </form>
    );
}

function NewPasswordForm({ email }: { email: string }) {
    const [state, action, pending] = useActionState(changePassword, { codeSentTo: email });
    return (
        <form action={action}>
            <p>Si {email} tiene cuenta, le enviamos un código. Vence en 30 minutos.</p>
            <label>Código <input name="code" autoComplete="one-time-code" autoCapitalize="characters" required maxLength={16} /></label>
            <label>Contraseña nueva (mínimo 10 caracteres) <input type="password" name="password" autoComplete="new-password" required minLength={10} maxLength={72} /></label>
            <Failure state={state} />
            <button disabled={pending}>Cambiar contraseña</button>
        </form>
    );
}
