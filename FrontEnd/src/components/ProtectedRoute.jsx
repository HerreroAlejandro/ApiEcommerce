import { Navigate, Outlet, useLocation } from 'react-router';
import { useAuth } from '../context/AuthContext';
import { Loading, ResourceError } from './ui';

export function ProtectedRoute({ roles }) {
  const { user, loading, error, retry, token } = useAuth();
  const location = useLocation();
  if (loading) return <Loading>Preparando tu cuenta…</Loading>;
  if (error)
    return (
      <div className="container section">
        <ResourceError error={error} retry={retry} />
      </div>
    );
  if (!user)
    return (
      <Navigate to="/ingresar" replace state={{ from: location.pathname + location.search }} />
    );
  if (roles?.length) {
    let userRoles = [];
    try {
      const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
      userRoles = Array.isArray(payload.roles) ? payload.roles : [];
    } catch {
      userRoles = [];
    }
    if (!roles.some((role) => userRoles.includes(role)))
      return (
        <div className="container section">
          <h1>Acceso restringido</h1>
          <p className="muted">Tu cuenta no tiene permisos para administrar productos.</p>
        </div>
      );
  }
  return <Outlet />;
}
