import { useCallback, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { useCart } from '../context/CartContext';
import { useResource } from '../hooks/useResource';
import {
  EmptyState,
  ErrorMessage,
  Field,
  Icon,
  Loading,
  PageTitle,
  ResourceError,
} from '../components/ui';

const addressFields = [
  ['recipientName', 'Nombre de quien recibe', 100, 'name'],
  ['phone', 'Teléfono de contacto', 25, 'tel'],
  ['street', 'Calle', 120, 'address-line1'],
  ['streetNumber', 'Número', 20, 'off'],
  ['apartment', 'Piso / departamento (opcional)', 80, 'address-line2'],
  ['city', 'Ciudad', 80, 'address-level2'],
  ['region', 'Provincia / región', 80, 'address-level1'],
  ['postalCode', 'Código postal', 20, 'postal-code'],
];

export function CheckoutPage() {
  const { cart, loading, error, refresh } = useCart();
  const physical = cart?.itemsCart?.some((item) => item.type === 'PHYSICAL');
  const load = useCallback(
    (signal) => (physical ? api.shippingRate(signal) : Promise.resolve({ shippingCost: 0 })),
    [physical],
  );
  const rate = useResource(load);
  const [busy, setBusy] = useState(false);
  const locked = useRef(false);
  const [problem, setProblem] = useState(null);
  const navigate = useNavigate();
  async function submit(event) {
    event.preventDefault();
    if (locked.current) return;
    locked.current = true;
    setBusy(true);
    setProblem(null);
    const values = Object.fromEntries(new FormData(event.currentTarget));
    try {
      const order = await api.createOrder(
        physical
          ? {
              shippingAddress: Object.fromEntries(
                Object.entries(values).map(([key, value]) => [key, value.trim()]),
              ),
            }
          : {},
      );
      refresh();
      navigate(`/pedidos/${order.idOrder}`, { replace: true });
    } catch (value) {
      setProblem(value);
    } finally {
      locked.current = false;
      setBusy(false);
    }
  }
  if (loading) return <Loading />;
  if (error)
    return (
      <div className="container section">
        <ResourceError error={error} retry={refresh} />
      </div>
    );
  if (!cart?.itemsCart?.length)
    return (
      <EmptyState
        title="Tu carrito está vacío"
        action={
          <Link className="button" to="/">
            Explorar productos
          </Link>
        }
      >
        Elegí tus productos antes de crear un pedido.
      </EmptyState>
    );
  const invalid = cart.itemsCart.some(
    (item) => !item.active || (item.type === 'PHYSICAL' && item.stockProduct < item.amountCartItem),
  );
  return (
    <div className="container section">
      <PageTitle eyebrow="Un paso más" title="Revisá tu compra">
        Primero creás el pedido. Después elegís cómo pagar.
      </PageTitle>
      <ErrorMessage error={problem} />
      <form className="two-column" onSubmit={submit}>
        <section className="panel">
          <h2>{physical ? '¿Dónde lo recibís?' : 'Tu compra es digital'}</h2>
          {physical ? (
            <>
              <p className="muted">Esta dirección quedará guardada en el pedido.</p>
              <div className="address-grid">
                {addressFields.map(([name, label, maxLength, autoComplete]) => (
                  <Field
                    key={name}
                    label={label}
                    name={name}
                    required={name !== 'apartment'}
                    maxLength={maxLength}
                    autoComplete={autoComplete}
                    type={name === 'phone' ? 'tel' : 'text'}
                  />
                ))}
                <label className="field">
                  <span>País</span>
                  <select className="input" name="countryCode" required defaultValue="AR">
                    <option value="AR">Argentina</option>
                  </select>
                </label>
              </div>
            </>
          ) : (
            <p className="muted">
              No necesitás una dirección. Una vez confirmado el pago, vas a poder acceder a las
              descargas desde el pedido.
            </p>
          )}
        </section>
        <aside className="summary">
          <h2>Resumen del pedido</h2>
          {cart.itemsCart.map((item) => (
            <div className="summary-row" key={item.idCartItem}>
              <span>
                {item.nameProduct} × {item.amountCartItem}
              </span>
              <strong>{money(item.subtotal)}</strong>
            </div>
          ))}
          <div className="summary-row">
            <span>Envío</span>
            <strong>
              {!physical
                ? 'No corresponde'
                : rate.loading
                  ? 'Consultando…'
                  : rate.error
                    ? 'No disponible'
                    : Number(rate.data?.shippingCost) === 0
                      ? 'Gratis'
                      : money(rate.data?.shippingCost)}
            </strong>
          </div>
          {physical && rate.error && <ResourceError error={rate.error} retry={rate.reload} />}
          <div className="summary-total">
            <span>Total</span>
            <strong>
              {money(Number(cart.total) + (physical ? Number(rate.data?.shippingCost || 0) : 0))}
            </strong>
          </div>
          {invalid && (
            <p className="stock-warning">
              Cambió la disponibilidad. <Link to="/carrito">Revisá el carrito.</Link>
            </p>
          )}
          <button
            className="button button-full"
            disabled={busy || invalid || (physical && (rate.loading || Boolean(rate.error)))}
          >
            {busy ? 'Creando pedido…' : 'Crear pedido'}
            <Icon name="arrow" />
          </button>
          <p className="summary-note">
            El stock se reserva por un tiempo limitado. Si una solicitud tarda o falla la conexión,
            revisá <Link to="/pedidos">Mis pedidos</Link> antes de repetirla.
          </p>
        </aside>
      </form>
    </div>
  );
}
