import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { api } from '../lib/api';
import { useAuth } from '../context/AuthContext';
import { ErrorMessage, Field, Icon, SuccessMessage } from '../components/ui';

const titles = {
  accountRecover: ['RecuperÃ¡ tu cuenta', 'RecuperÃ¡ tu cuenta', 'Te enviaremos instrucciones al correo asociado a una cuenta desactivada.'],
  accountActivate: ['ReactivÃ¡ tu cuenta', 'ReactivÃ¡ tu cuenta', 'IngresÃ¡ el token recibido por correo para volver a activar la cuenta.'],
  login: [
    'Qué bueno verte de nuevo',
    'Ingresá a tu cuenta',
    'Tu carrito, tus compras y todo lo que elegiste, en un solo lugar.',
  ],
  register: [
    'Empezá a descubrir',
    'Creá tu cuenta',
    'Registrate y verificá tu correo para empezar a comprar.',
  ],
  verify: [
    'Un paso más',
    'Verificá tu correo',
    'Confirmá el token que recibiste para activar tu cuenta.',
  ],
  recover: [
    'Recuperá el acceso',
    '¿Olvidaste tu contraseña?',
    'Te enviaremos instrucciones para elegir una nueva.',
  ],
  reset: [
    'Volvé a tu cuenta',
    'Elegí una nueva contraseña',
    'Usá el token recibido por correo para cambiar tu contraseña.',
  ],
};

export function AuthPage({ mode = 'login' }) {
  const auth = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [token, setToken] = useState(() => new URLSearchParams(location.search).get('token') || '');
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [completed, setCompleted] = useState(false);
  const [resendEmail, setResendEmail] = useState('');
  const [eyebrow, title, description] = titles[mode];

  useEffect(() => {
    if (new URLSearchParams(location.search).has('token')) {
      navigate(location.pathname, { replace: true });
    }
  }, [location.pathname, location.search, navigate]);

  async function submit(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setError(null);
    setMessage('');
    setBusy(true);
    try {
      if (['register', 'reset'].includes(mode)) {
        if (values.password !== values.confirmPassword)
          throw new Error('Las contraseñas no coinciden.');
        if (new TextEncoder().encode(values.password).length > 72)
          throw new Error('La contraseña es demasiado larga (máximo 72 bytes).');
      }
      if (mode === 'login') {
        await auth.login({ email: values.email.trim(), password: values.password });
        const from = location.state?.from;
        navigate(
          typeof from === 'string' && from.startsWith('/') && !from.startsWith('//')
            ? from
            : '/cuenta',
          { replace: true },
        );
      } else if (mode === 'register') {
        await api.register({
          firstName: values.firstName.trim(),
          lastName: values.lastName.trim(),
          email: values.email.trim(),
          password: values.password,
          ...(values.phone ? { phone: values.phone.trim() } : {}),
        });
        setMessage(
          'Tu cuenta está pendiente de verificación. Revisá tu correo; si no llega, podés pedir un reenvío.',
        );
        setResendEmail(values.email.trim());
        setCompleted(true);
      } else if (mode === 'verify') {
        await api.verifyEmail(token.trim());
        setMessage('Correo verificado. Ya podés ingresar a tu cuenta.');
        setCompleted(true);
        setToken('');
      } else if (mode === 'accountRecover') {
        await api.requestAccountRecovery(values.email.trim());
        setMessage('Si la cuenta está desactivada, recibirás instrucciones para recuperarla.');
        setCompleted(true);
      } else if (mode === 'accountActivate') {
        await api.activateAccountRecovery(token.trim());
        setMessage('La cuenta está activa nuevamente. Ya podés ingresar.');
        setCompleted(true);
        setToken('');
      } else if (mode === 'recover') {
        await api.recoverPassword(values.email.trim());
        setMessage('Si existe una cuenta con ese correo, recibirás las instrucciones.');
      } else {
        await api.resetPassword(token.trim(), {
          newPassword: values.password,
          confirmPassword: values.confirmPassword,
        });
        setMessage('Contraseña actualizada. Ingresá nuevamente con tu nueva contraseña.');
        setCompleted(true);
        setToken('');
      }
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }
  async function resend(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      await api.resendVerification(resendEmail.trim());
      setMessage(
        'Si tu cuenta está pendiente, recibirás un correo. Los reenvíos tienen un límite de frecuencia.',
      );
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="container auth-section">
      <aside className="auth-story">
        <span className="eyebrow">Una cuenta. Muchas posibilidades.</span>
        <h2>
          Lo que elegís,
          <br />
          más <em>cerca tuyo.</em>
        </h2>
        <p>
          Armá tu carrito, seguí tus pedidos y disfrutá tus productos digitales desde tu cuenta.
        </p>
        <div className="auth-illustration" aria-hidden="true">
          <span className="auth-circle" />
          <Icon name="bag" size={100} />
          <span className="auth-star">✳</span>
        </div>
        <span className="story-caption">FÍSICOS + DIGITALES</span>
      </aside>
      <div className="auth-form-panel">
        <span className="eyebrow">{eyebrow}</span>
        <h1>{title}</h1>
        <p className="muted">{description}</p>
        <ErrorMessage error={error} />
        <SuccessMessage>{message}</SuccessMessage>
        {!completed && (
          <form onSubmit={submit} className="form-stack">
            {mode === 'register' && (
              <div className="form-row">
                <Field
                  label="Nombre"
                  name="firstName"
                  required
                  minLength={2}
                  maxLength={25}
                  autoComplete="given-name"
                />
                <Field
                  label="Apellido"
                  name="lastName"
                  required
                  minLength={2}
                  maxLength={25}
                  autoComplete="family-name"
                />
              </div>
            )}
            {['login', 'register', 'recover', 'accountRecover'].includes(mode) && (
              <Field
                label="Correo electrónico"
                name="email"
                type="email"
                required
                maxLength={254}
                autoComplete="email"
                placeholder="vos@ejemplo.com"
              />
            )}
            {mode === 'register' && (
              <Field
                label="Teléfono (opcional)"
                name="phone"
                type="tel"
                minLength={8}
                maxLength={20}
                autoComplete="tel"
              />
            )}
            {['verify', 'reset', 'accountActivate'].includes(mode) && (
              <Field
                label="Token del correo"
                value={token}
                onChange={(event) => setToken(event.target.value)}
                required
                maxLength={128}
                autoComplete="off"
              />
            )}
            {['login', 'register', 'reset'].includes(mode) && (
              <Field
                label={mode === 'reset' ? 'Nueva contraseña' : 'Contraseña'}
                name="password"
                type="password"
                required
                minLength={mode === 'login' ? undefined : 8}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                hint={
                  mode !== 'login'
                    ? 'Al menos 8 caracteres. No compartas tu contraseña.'
                    : undefined
                }
              />
            )}
            {['register', 'reset'].includes(mode) && (
              <Field
                label="Repetir contraseña"
                name="confirmPassword"
                type="password"
                required
                minLength={8}
                autoComplete="new-password"
              />
            )}
            {mode === 'login' && (
              <Link className="form-link" to="/recuperar-contrasena">
                Olvidé mi contraseña
              </Link>
            )}
            <button className="button button-full" disabled={busy}>
              {busy
                ? 'Procesando…'
                : {
                    login: 'Ingresar',
                    accountRecover: 'Solicitar recuperación',
                    accountActivate: 'Reactivar cuenta',
                    register: 'Crear cuenta',
                    verify: 'Confirmar correo',
                    recover: 'Enviar instrucciones',
                    reset: 'Cambiar contraseña',
                  }[mode]}
              <Icon name="arrow" size={18} />
            </button>
          </form>
        )}
        {completed && (
          <Link
            className="button button-full"
            to={mode === 'register' ? '/verificar-correo' : mode === 'accountRecover' ? '/reactivar-cuenta' : '/ingresar'}
          >
            {mode === 'register' ? 'Tengo un token de verificación' : 'Ingresar a mi cuenta'}
            <Icon name="arrow" />
          </Link>
        )}
        {mode === 'login' && (
          <>
            <p className="auth-switch">
              ¿Todavía no tenés cuenta? <Link to="/registrarse">Registrate</Link>
            </p>
            <p className="auth-switch">
              <Link to="/verificar-correo">Necesito verificar mi correo</Link>
            </p>
            <p className="auth-switch">
              <Link to="/recuperar-cuenta">Desactivé mi cuenta y quiero recuperarla</Link>
            </p>
          </>
        )}
        {mode === 'register' && !completed && (
          <p className="auth-switch">
            ¿Ya tenés cuenta? <Link to="/ingresar">Ingresá</Link>
          </p>
        )}
        {mode === 'recover' && (
          <p className="auth-switch">
            <Link to="/restablecer-contrasena">Ya tengo un token</Link>
          </p>
        )}
        {['verify', 'register'].includes(mode) && (mode === 'verify' || completed) && (
          <form className="resend-form" onSubmit={resend}>
            <h3>¿No llegó el correo?</h3>
            <Field
              label="Tu correo electrónico"
              type="email"
              value={resendEmail}
              onChange={(event) => setResendEmail(event.target.value)}
              required
              maxLength={254}
              autoComplete="email"
            />
            <button className="text-button" disabled={busy}>
              Solicitar otro correo
            </button>
          </form>
        )}
      </div>
    </section>
  );
}
