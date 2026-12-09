import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/api';
import { ErrorMessage, Field, Icon, PageTitle, SuccessMessage } from '../components/ui';

export function AccountPage() {
  const { user, setUser, logout } = useAuth();
  const navigate = useNavigate();
  const [editing, setEditing] = useState(false);
  const [editingPassword, setEditingPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const [securityBusy, setSecurityBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [securityError, setSecurityError] = useState(null);
  const [securityMessage, setSecurityMessage] = useState('');
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setMessage('');
    const values = Object.fromEntries(new FormData(event.currentTarget));
    const body = Object.fromEntries(
      Object.entries(values)
        .map(([key, value]) => [key, value.trim()])
        .filter(([, value]) => value !== ''),
    );
    try {
      setUser(await api.updateProfile(body));
      setEditing(false);
      setMessage('Tus datos se actualizaron.');
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }
  async function changePassword(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setSecurityBusy(true);
    setSecurityError(null);
    setSecurityMessage('');
    try {
      await api.resetMyPassword(values);
      setEditingPassword(false);
      setSecurityMessage('La contraseña cambió. Cerramos esta sesión para que vuelvas a ingresar.');
      window.setTimeout(() => { logout(); navigate('/ingresar', { replace: true }); }, 900);
    } catch (problem) { setSecurityError(problem); }
    finally { setSecurityBusy(false); }
  }
  async function deactivate() {
    if (!window.confirm('¿Querés desactivar tu cuenta? Se cerrará tu sesión y podrás solicitar su recuperación por correo.')) return;
    setSecurityBusy(true);
    setSecurityError(null);
    setSecurityMessage('');
    try {
      await api.deactivateMyAccount();
      logout();
      navigate('/ingresar', { replace: true });
    } catch (problem) { setSecurityError(problem); }
    finally { setSecurityBusy(false); }
  }
  return (
    <div className="container section">
      <PageTitle
        eyebrow="Tu espacio"
        title={`Hola, ${user.firstName}`}
        action={
          <button className="text-button" onClick={logout}>
            Cerrar sesión
          </button>
        }
      >
        Desde acá podés administrar tus datos y consultar tus compras.
      </PageTitle>
      <div className="account-grid">
        <section className="panel">
          <h2>Mis datos</h2>
          <dl className="account-profile-data">
            <div><dt>Nombre</dt><dd>{user.firstName} {user.lastName}</dd></div>
            <div><dt>Correo de acceso</dt><dd>{user.email}</dd></div>
            <div><dt>Teléfono</dt><dd>{user.phone || 'Sin cargar'}</dd></div>
          </dl>
          <ErrorMessage error={error} />
          <SuccessMessage>{message}</SuccessMessage>
          {!editing && <button type="button" className="button button-outline" onClick={() => {
            setMessage('');
            setEditing(true);
          }}>Editar mis datos</button>}
          {editing && <form className="form-stack" onSubmit={submit}>
            <div className="form-row">
              <Field
                label="Nombre"
                name="firstName"
                defaultValue={user.firstName}
                required
                minLength={2}
                maxLength={25}
                autoComplete="given-name"
              />
              <Field
                label="Apellido"
                name="lastName"
                defaultValue={user.lastName}
                required
                minLength={2}
                maxLength={25}
                autoComplete="family-name"
              />
            </div>
            <Field
              label="Teléfono"
              name="phone"
              type="tel"
              defaultValue={user.phone || ''}
              minLength={8}
              maxLength={20}
              autoComplete="tel"
            />
            <button className="button" disabled={busy}>
              {busy ? 'Guardando…' : 'Guardar cambios'}
            </button>
            <button type="button" className="text-button" disabled={busy} onClick={() => {
              setError(null);
              setEditing(false);
            }}>Cancelar</button>
          </form>}
        </section>
        <aside className="stack">
          <section className="panel account-security">
            <h2>Seguridad</h2>
            <ErrorMessage error={securityError} />
            <SuccessMessage>{securityMessage}</SuccessMessage>
            {!editingPassword && <button type="button" className="button button-outline" disabled={securityBusy || Boolean(securityMessage)} onClick={() => setEditingPassword(true)}>Cambiar contraseña</button>}
            {editingPassword && <form className="form-stack" onSubmit={changePassword}>
              <Field label="Contraseña actual" name="currentPassword" type="password" required autoComplete="current-password" />
              <Field label="Nueva contraseña" name="newPassword" type="password" required minLength={8} maxLength={72} autoComplete="new-password" />
              <Field label="Confirmar nueva contraseña" name="confirmPassword" type="password" required minLength={8} maxLength={72} autoComplete="new-password" />
              <button className="button button-outline" disabled={securityBusy}>{securityBusy ? 'Guardando…' : 'Cambiar contraseña'}</button>
              <button type="button" className="text-button" disabled={securityBusy} onClick={() => {
                setSecurityError(null);
                setEditingPassword(false);
              }}>Cancelar</button>
            </form>}
            <div className="account-deactivate">
              <p className="muted">La desactivación cierra tu sesión. Podrás pedir un enlace de recuperación desde el ingreso.</p>
              <button className="text-button danger" disabled={securityBusy} onClick={deactivate}>Desactivar mi cuenta</button>
            </div>
          </section>
          <Link className="account-tile" to="/pedidos">
            <Icon name="box" size={30} />
            <h2>Mis pedidos</h2>
            <p>Pagos, seguimiento y descargas.</p>
            <Icon name="arrow" />
          </Link>
          <Link className="account-tile" to="/carrito">
            <Icon name="bag" size={30} />
            <h2>Mi carrito</h2>
            <p>Volvé a lo que estuviste eligiendo.</p>
            <Icon name="arrow" />
          </Link>
        </aside>
      </div>
    </div>
  );
}
