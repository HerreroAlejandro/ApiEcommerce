import { useEffect } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { Icon } from './ui';

export function Layout() {
  const { user, logout, token } = useAuth();
  const { count } = useCart();
  const location = useLocation();
  const navigate = useNavigate();
  let canManageProducts = false;
  let canManageUsers = false;
  let canCreateStoreSales = false;
  try {
    const payload = token && JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    canManageProducts = payload?.roles?.some((role) => ['ADMIN', 'SUPPORT'].includes(role)) || false;
    canManageUsers = payload?.roles?.includes('ADMIN') || false;
    canCreateStoreSales = payload?.roles?.some((role) => ['ADMIN', 'SELLER'].includes(role)) || false;
  } catch {
    canManageProducts = false;
  }
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [location.pathname]);
  function leave() {
    logout();
    navigate('/');
  }
  return (
    <>
      <a className="skip-link" href="#contenido">
        Saltar al contenido
      </a>
      <div className="announcement">Un lugar para descubrir. Muchas formas de elegir.</div>
      <header className="site-header">
        <div className="container header-inner">
          <Link className="brand" to="/" aria-label="Tienda, inicio">
            <span className="brand-mark">t.</span>
            <span>
              tienda<span className="brand-dot">.</span>
            </span>
          </Link>
          <nav className="main-nav" aria-label="Principal">
            <Link
              to="/"
              className={
                location.pathname === '/' && !location.search.includes('type=') ? 'selected' : ''
              }
            >
              Explorar
            </Link>
            <Link
              to="/?type=PHYSICAL"
              className={
                location.pathname === '/' && location.search.includes('PHYSICAL') ? 'selected' : ''
              }
            >
              Físicos
            </Link>
            <Link
              to="/?type=DIGITAL"
              className={
                location.pathname === '/' && location.search.includes('DIGITAL') ? 'selected' : ''
              }
            >
              Digitales
            </Link>
            {user && canManageProducts && (
              <>
                <Link to="/admin/productos" className={location.pathname === '/admin/productos' ? 'selected' : ''}>
                  Productos
                </Link>
                <Link to="/admin/pedidos" className={location.pathname.startsWith('/admin/pedidos') ? 'selected' : ''}>
                  Pedidos
                </Link>
                <Link to="/admin/contracargos" className={location.pathname === '/admin/contracargos' ? 'selected' : ''}>
                  Contracargos
                </Link>
                <Link to="/admin/devoluciones" className={location.pathname === '/admin/devoluciones' ? 'selected' : ''}>
                  Devoluciones
                </Link>
                <Link to="/admin/descargas" className={location.pathname === '/admin/descargas' ? 'selected' : ''}>
                  Descargas
                </Link>
                <Link to="/admin/carritos" className={location.pathname === '/admin/carritos' ? 'selected' : ''}>
                  Carritos
                </Link>
                {canManageUsers && <>
                  <Link to="/admin/pagos" className={location.pathname === '/admin/pagos' ? 'selected' : ''}>Pagos</Link>
                  <Link to="/admin/usuarios" className={location.pathname === '/admin/usuarios' ? 'selected' : ''}>Usuarios</Link>
                </>}
              </>
            )}
            {user && canCreateStoreSales && (
              <Link to="/admin/ventas-presenciales" className={location.pathname === '/admin/ventas-presenciales' ? 'selected' : ''}>
                Ventas locales
              </Link>
            )}
          </nav>
          <div className="header-actions">
            {user ? (
              <>
                <Link className="account-link" to="/cuenta">
                  <Icon name="user" />
                  <span>{user.firstName}</span>
                </Link>
                <button className="text-button logout" onClick={leave}>
                  Salir
                </button>
              </>
            ) : (
              <Link className="account-link" to="/ingresar">
                <Icon name="user" />
                <span>Ingresar</span>
              </Link>
            )}
            <Link className="cart-link" to="/carrito" aria-label={`Carrito, ${count} unidades`}>
              <Icon name="bag" />
              <span className="cart-count">{count}</span>
            </Link>
          </div>
        </div>
      </header>
      <main id="contenido" className="main-content">
        <Outlet />
      </main>
      <footer className="site-footer">
        <div className="container footer-inner">
          <div>
            <Link className="brand" to="/">
              <span className="brand-mark">t.</span>
              <span>tienda.</span>
            </Link>
            <p>Físicos o digitales. Encontrá lo que va con vos.</p>
          </div>
          <nav aria-label="Enlaces del pie">
            <Link to="/">Catálogo</Link>
            <Link to="/pedidos">Mis pedidos</Link>
            <Link to="/cuenta">Mi cuenta</Link>
          </nav>
          <small>© {new Date().getFullYear()} Tienda</small>
        </div>
      </footer>
    </>
  );
}
