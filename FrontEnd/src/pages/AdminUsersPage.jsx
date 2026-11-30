import { useCallback, useEffect, useState } from 'react';
import { api } from '../lib/api';
import { useAuth } from '../context/AuthContext';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const roleOptions = ['ADMIN', 'SUPPORT', 'CLIENT', 'SELLER'];

const statusNames = {
  ACTIVE: 'Activa',
  BLOCKED: 'Bloqueada',
  DEACTIVATED: 'Desactivada',
  PENDING_VERIFICATION: 'Pendiente de verificación',
};

const dateTime = (value) => value ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

export function AdminUsersPage() {
  const { user: currentUser } = useAuth();
  const [result, setResult] = useState(null);
  const [page, setPage] = useState(0);
  const [role, setRole] = useState('');
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [email, setEmail] = useState('');
  const [search, setSearch] = useState({ role: '', firstName: '', lastName: '', email: '' });
  const [selected, setSelected] = useState(null);
  const [history, setHistory] = useState(null);
  const [historyPage, setHistoryPage] = useState(0);
  const [roleHistory, setRoleHistory] = useState(null);
  const [roleHistoryPage, setRoleHistoryPage] = useState(0);
  const [action, setAction] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');

  const loadUsers = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (search.email) {
        const user = await api.adminUserByEmail(search.email);
        setResult({ content: [user], totalPages: 1, totalElements: 1 });
      } else if (search.firstName && search.lastName) {
        const users = await api.adminUsersByName(search.firstName, search.lastName);
        setResult({ content: users, totalPages: 1, totalElements: users.length });
      } else {
        setResult(await api.adminUsers({ page, size: 10, role: search.role, sort: 'id,asc' }));
      }
    } catch (problem) {
      setError(problem);
    } finally {
      setLoading(false);
    }
  }, [page, search]);

  useEffect(() => { loadUsers(); }, [loadUsers]);

  async function loadDetail(id) {
    setBusy(true);
    setError(null);
    setMessage('');
    setHistory(null);
    setRoleHistory(null);
    setAction(null);
    try {
      setSelected(await api.adminUser(id));
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function loadHistory(id, nextPage = 0) {
    setBusy(true);
    setError(null);
    try {
      setHistory(await api.adminUserStatusHistory(id, nextPage, 10));
      setHistoryPage(nextPage);
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function loadRoleHistory(id, nextPage = 0) {
    setBusy(true);
    setError(null);
    try {
      setRoleHistory(await api.adminUserRoleHistory(id, nextPage, 10));
      setRoleHistoryPage(nextPage);
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  function applySearch(event) {
    event.preventDefault();
    const cleanFirst = firstName.trim();
    const cleanLast = lastName.trim();
    if (Boolean(cleanFirst) !== Boolean(cleanLast)) {
      setError(new Error('Para buscar por nombre, completá nombre y apellido.'));
      return;
    }
    const cleanEmail = email.trim();
    if (cleanEmail && (cleanFirst || cleanLast || role)) {
      setError(new Error('La búsqueda por correo se usa por separado. Limpiá los otros criterios.'));
      return;
    }
    if (cleanFirst && role) {
      setError(new Error('La búsqueda por nombre no se puede combinar con el filtro por rol. Elegí uno de los dos criterios.'));
      return;
    }
    setError(null);
    setSelected(null);
    setPage(0);
    setSearch({ role, firstName: cleanFirst, lastName: cleanLast, email: cleanEmail });
  }

  async function submitAction(event) {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const values = Object.fromEntries(formData);
    setBusy(true);
    setError(null);
    try {
      if (action.kind === 'password') {
        await api.resetAdminUserPassword(selected.id, values.newPassword, values.confirmPassword);
        setMessage('Se restableció la contraseña. La cuenta deberá iniciar sesión nuevamente.');
      } else if (action.kind === 'roles') {
        await api.updateAdminUserRoles(selected.id, formData.getAll('roles'), values.reason.trim());
        setMessage('Se actualizaron los roles. El usuario deberá iniciar sesión nuevamente.');
      } else {
        await api.changeAdminUserStatus(selected.id, action.kind, values.reason.trim());
        setMessage('Se actualizó el estado de la cuenta.');
      }
      setAction(null);
      setSelected(await api.adminUser(selected.id));
      await loadUsers();
      if (history) await loadHistory(selected.id, historyPage);
      if (roleHistory || action.kind === 'roles') await loadRoleHistory(selected.id, roleHistoryPage);
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  function showAction(kind, title) {
    setError(null);
    setAction({ kind, title });
  }

  const users = result?.content || [];
  return (
    <div className="container section admin-users">
      <PageTitle eyebrow="Administración" title="Usuarios">
        Consultá las cuentas y gestioná su estado con un motivo registrado en el historial.
      </PageTitle>
      <ErrorMessage error={error} />
      <SuccessMessage>{message}</SuccessMessage>

      <form className="panel admin-user-filters" onSubmit={applySearch}>
        <label className="field"><span>Rol</span><select className="input" value={role} onChange={(event) => setRole(event.target.value)}><option value="">Todos</option>{roleOptions.map((value) => <option key={value} value={value}>{value}</option>)}</select></label>
        <Field label="Nombre" value={firstName} onChange={(event) => setFirstName(event.target.value)} maxLength={25} placeholder="Nombre" />
        <Field label="Apellido" value={lastName} onChange={(event) => setLastName(event.target.value)} maxLength={25} placeholder="Apellido" />
        <Field label="Correo exacto" type="email" value={email} onChange={(event) => setEmail(event.target.value)} maxLength={254} placeholder="cliente@correo.com" />
        <div className="admin-actions"><button className="button button-small">Buscar</button><button type="button" className="button button-outline button-small" onClick={() => { setRole(''); setFirstName(''); setLastName(''); setEmail(''); setSearch({ role: '', firstName: '', lastName: '', email: '' }); setSelected(null); setPage(0); }}>Limpiar</button></div>
      </form>

      <div className="admin-users-layout">
        <section className="admin-user-results" aria-label="Resultados de usuarios">
          {loading ? <Loading>Cargando usuarios…</Loading> : users.length === 0 ? <div className="panel admin-empty"><h2>No hay usuarios para mostrar</h2><p className="muted">Probá cambiar el filtro o la búsqueda.</p></div> : users.map((user) => (
            <button className={`panel admin-user-row ${selected?.id === user.id ? 'is-selected' : ''}`} key={user.id} onClick={() => loadDetail(user.id)} disabled={busy}>
              <span className={`admin-status ${user.status === 'ACTIVE' ? 'is-active' : ''}`}>{statusNames[user.status] || user.status}</span>
              <strong>{user.firstName} {user.lastName}</strong>
              <span>{user.email}</span>
              <small>#{user.id}</small>
            </button>
          ))}
          {result && !search.firstName && !search.email && <Pagination page={page} totalPages={result.totalPages || 0} onChange={setPage} />}
        </section>

        {selected ? (
          <section className="panel admin-user-detail">
            <div className="admin-panel-heading"><div><span className="eyebrow">Cuenta #{selected.id}</span><h2>{selected.firstName} {selected.lastName}</h2></div><button className="text-button" onClick={() => { setSelected(null); setHistory(null); setAction(null); }}>Cerrar</button></div>
            <dl className="admin-user-data"><div><dt>Correo</dt><dd>{selected.email}</dd></div><div><dt>Teléfono</dt><dd>{selected.phone || 'No informado'}</dd></div><div><dt>Estado</dt><dd><span className={`admin-status ${selected.status === 'ACTIVE' ? 'is-active' : ''}`}>{statusNames[selected.status] || selected.status}</span></dd></div><div><dt>Roles</dt><dd>{selected.roles?.length ? selected.roles.join(', ') : 'Sin roles'}</dd></div></dl>
            <div className="admin-actions admin-user-actions">
              {currentUser?.email?.toLowerCase() !== selected.email?.toLowerCase() && <button className="button button-outline button-small" onClick={() => showAction('roles', 'Administrar roles')}>Administrar roles</button>}
              {selected.status === 'ACTIVE' && <button className="button button-outline button-small" onClick={() => showAction('block', 'Bloquear cuenta')}>Bloquear</button>}
              {selected.status === 'BLOCKED' && <button className="button button-outline button-small" onClick={() => showAction('unblock', 'Desbloquear cuenta')}>Desbloquear</button>}
              {selected.status === 'DEACTIVATED' && <button className="button button-outline button-small" onClick={() => showAction('activate', 'Reactivar cuenta')}>Reactivar</button>}
              {selected.status === 'PENDING_VERIFICATION' && <p className="muted">La cuenta debe completar la verificación del correo para activarse.</p>}
              <button className="button button-outline button-small" onClick={() => showAction('password', 'Restablecer contraseña')}>Restablecer contraseña</button>
              <button className="button button-outline button-small" onClick={() => loadHistory(selected.id)}>Ver historial</button>
              <button className="button button-outline button-small" onClick={() => loadRoleHistory(selected.id)}>Historial de roles</button>
            </div>

            {action && <form className="admin-user-action-form" onSubmit={submitAction}><h3>{action.title}</h3>{action.kind === 'password' ? <><Field label="Nueva contraseña" name="newPassword" type="password" required minLength={8} maxLength={72} autoComplete="new-password" /><Field label="Confirmar contraseña" name="confirmPassword" type="password" required minLength={8} maxLength={72} autoComplete="new-password" /></> : action.kind === 'roles' ? <><p className="muted">Los roles pueden combinarse. No se puede modificar la propia cuenta ni retirar el último ADMIN activo. Al guardar, se invalidarán las sesiones actuales del usuario.</p><fieldset className="admin-role-options"><legend>Roles</legend>{roleOptions.map((value) => <label key={value}><input type="checkbox" name="roles" value={value} defaultChecked={selected.roles?.includes(value)} />{value}</label>)}</fieldset><Field label="Motivo (quedará en el historial)" name="reason" required maxLength={500} minLength={3} /></> : <Field label="Motivo (quedará en el historial)" name="reason" required maxLength={500} minLength={3} />}<div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Guardando…' : 'Confirmar'}</button><button type="button" className="button button-outline button-small" onClick={() => setAction(null)}>Cancelar</button></div></form>}

            {history && <div className="admin-history"><div className="admin-panel-heading"><h3>Historial de estado</h3><button className="text-button" onClick={() => setHistory(null)}>Ocultar</button></div>{history.content?.length ? history.content.map((entry) => <article className="admin-history-entry" key={entry.id}><div><strong>{statusNames[entry.previousStatus] || entry.previousStatus || '—'} → {statusNames[entry.newStatus] || entry.newStatus}</strong><time>{dateTime(entry.createdAt)}</time></div><p>{entry.reason}</p><small>{entry.source} · operador #{entry.actorUserId ?? '—'}</small></article>) : <p className="muted">No hay cambios de estado registrados.</p>}<Pagination page={historyPage} totalPages={history.totalPages || 0} onChange={(value) => loadHistory(selected.id, value)} /></div>}
            {roleHistory && <div className="admin-history"><div className="admin-panel-heading"><h3>Historial de roles</h3><button className="text-button" onClick={() => setRoleHistory(null)}>Ocultar</button></div>{roleHistory.content?.length ? roleHistory.content.map((entry) => <article className="admin-history-entry" key={entry.id}><div><strong>{entry.previousRoles || 'Sin roles'} → {entry.newRoles}</strong><time>{dateTime(entry.createdAt)}</time></div><p>{entry.reason}</p><small>Operador #{entry.actorUserId}</small></article>) : <p className="muted">No hay cambios de roles registrados.</p>}<Pagination page={roleHistoryPage} totalPages={roleHistory.totalPages || 0} onChange={(value) => loadRoleHistory(selected.id, value)} /></div>}
          </section>
        ) : <aside className="panel admin-user-placeholder"><h2>Detalle de usuario</h2><p className="muted">Seleccioná una cuenta para consultar sus datos, estado e historial.</p></aside>}
      </div>
    </div>
  );
}
