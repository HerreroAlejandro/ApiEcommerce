import { Link, Route, Routes, useLocation } from 'react-router';
import { Layout } from './components/Layout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { EmptyState } from './components/ui';
import { CatalogPage } from './pages/CatalogPage';
import { ProductPage } from './pages/ProductPage';
import { AuthPage } from './pages/AuthPage';
import { CartPage } from './pages/CartPage';
import { CheckoutPage } from './pages/CheckoutPage';
import { OrdersPage, OrderPage, PaymentReturnPage } from './pages/OrdersPage';
import { AccountPage } from './pages/AccountPage';
import { AdminProductsPage } from './pages/AdminProductsPage';
import { AdminUsersPage } from './pages/AdminUsersPage';
import { AdminOrderPage, AdminOrdersPage } from './pages/AdminOrdersPage';
import { AdminPaymentsPage } from './pages/AdminPaymentsPage';
import { AdminChargebacksPage } from './pages/AdminChargebacksPage';
import { AdminPhysicalReturnsPage } from './pages/AdminPhysicalReturnsPage';
import { AdminDigitalDeliveriesPage } from './pages/AdminDigitalDeliveriesPage';
import { AdminCartsPage } from './pages/AdminCartsPage';
import { AdminStoreSalesPage } from './pages/AdminStoreSalesPage';

export default function App() {
  const location = useLocation();
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<CatalogPage />} />
        <Route path="productos/:id" element={<ProductPage key={location.pathname} />} />
        <Route path="ingresar" element={<AuthPage key="login" mode="login" />} />
        <Route path="registrarse" element={<AuthPage key="register" mode="register" />} />
        <Route path="verificar-correo" element={<AuthPage key="verify" mode="verify" />} />
        <Route path="verify-email" element={<AuthPage key="verify-en" mode="verify" />} />
        <Route path="recuperar-contrasena" element={<AuthPage key="recover" mode="recover" />} />
        <Route path="restablecer-contrasena" element={<AuthPage key="reset" mode="reset" />} />
        <Route path="recuperar-cuenta" element={<AuthPage key="account-recovery" mode="accountRecover" />} />
        <Route path="reactivar-cuenta" element={<AuthPage key="account-activate" mode="accountActivate" />} />
        <Route element={<ProtectedRoute />}>
          <Route path="carrito" element={<CartPage />} />
          <Route path="comprar" element={<CheckoutPage />} />
          <Route path="pedidos" element={<OrdersPage />} />
          <Route path="pedidos/:id" element={<OrderPage />} />
          <Route path="cuenta" element={<AccountPage />} />
          <Route path="pago/resultado" element={<PaymentReturnPage />} />
        </Route>
        <Route element={<ProtectedRoute roles={['ADMIN', 'SUPPORT']} />}>
          <Route path="admin/productos" element={<AdminProductsPage />} />
          <Route path="admin/contracargos" element={<AdminChargebacksPage />} />
          <Route path="admin/devoluciones" element={<AdminPhysicalReturnsPage />} />
          <Route path="admin/descargas" element={<AdminDigitalDeliveriesPage />} />
          <Route path="admin/carritos" element={<AdminCartsPage />} />
        </Route>
        <Route element={<ProtectedRoute roles={['ADMIN', 'SUPPORT', 'SELLER']} />}>
          <Route path="admin/pedidos" element={<AdminOrdersPage />} />
          <Route path="admin/pedidos/:id" element={<AdminOrderPage />} />
        </Route>
        <Route element={<ProtectedRoute roles={['ADMIN', 'SELLER']} />}>
          <Route path="admin/ventas-presenciales" element={<AdminStoreSalesPage />} />
        </Route>
        <Route element={<ProtectedRoute roles={['ADMIN']} />}>
          <Route path="admin/usuarios" element={<AdminUsersPage />} />
          <Route path="admin/pagos" element={<AdminPaymentsPage />} />
        </Route>
        <Route
          path="*"
          element={
            <EmptyState
              icon="search"
              title="Esta página no está por acá"
              action={
                <Link className="button" to="/">
                  Volver a la tienda
                </Link>
              }
            >
              Podés seguir explorando desde el catálogo.
            </EmptyState>
          }
        />
      </Route>
    </Routes>
  );
}
