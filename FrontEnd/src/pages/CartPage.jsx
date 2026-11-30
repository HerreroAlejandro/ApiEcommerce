import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { useCart } from '../context/CartContext';
import {
  EmptyState,
  ErrorMessage,
  Icon,
  Loading,
  PageTitle,
  ProductImage,
  ResourceError,
} from '../components/ui';

export function CartPage() {
  const { cart, loading, error, refresh } = useCart();
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState(null);
  async function mutate(action) {
    setBusy(true);
    setProblem(null);
    try {
      await action();
      refresh();
    } catch (value) {
      setProblem(value);
      refresh();
    } finally {
      setBusy(false);
    }
  }
  if (loading) return <Loading>Preparando tu carrito…</Loading>;
  if (error)
    return (
      <div className="container section">
        <ResourceError error={error} retry={refresh} />
      </div>
    );
  const items = cart?.itemsCart || [];
  const invalid = items.some(
    (item) => !item.active || (item.type === 'PHYSICAL' && item.stockProduct < item.amountCartItem),
  );
  return (
    <div className="container section">
      <PageTitle
        eyebrow="Tus elegidos"
        title="Mi carrito"
        action={
          <Link className="text-button" to="/">
            Seguir explorando <Icon name="arrow" size={16} />
          </Link>
        }
      >
        Los precios se actualizan con el valor vigente del producto.
      </PageTitle>
      <ErrorMessage error={problem} />
      {!items.length ? (
        <EmptyState
          title="Tu carrito espera una buena elección"
          action={
            <Link className="button" to="/">
              Explorar productos <Icon name="arrow" />
            </Link>
          }
        >
          Descubrí productos físicos y digitales para empezar.
        </EmptyState>
      ) : (
        <div className="two-column">
          <div className="cart-list">
            {items.map((item) => (
              <article className="cart-item" key={item.idCartItem}>
                <Link to={`/productos/${item.productId}`}>
                  <ProductImage src={item.imageUrl} name={item.nameProduct} type={item.type} />
                </Link>
                <div className="cart-item-info">
                  <span className="product-category">
                    {item.type === 'DIGITAL' ? 'Digital' : 'Físico'}
                  </span>
                  <Link to={`/productos/${item.productId}`}>
                    <h2>{item.nameProduct}</h2>
                  </Link>
                  <p>{money(item.priceProduct)} / unidad</p>
                  {!item.active ? (
                    <span className="stock-warning">Producto no disponible</span>
                  ) : item.type === 'PHYSICAL' && item.stockProduct < item.amountCartItem ? (
                    <span className="stock-warning">
                      Quedan {item.stockProduct} unidades. Ajustá la cantidad.
                    </span>
                  ) : null}
                  <div className="item-controls">
                    {item.type === 'PHYSICAL' && (
                      <div className="stepper">
                        <button
                          aria-label={`Quitar una unidad de ${item.nameProduct}`}
                          disabled={busy || item.amountCartItem <= 1}
                          onClick={() =>
                            mutate(() => api.updateItem(item.idCartItem, item.amountCartItem - 1))
                          }
                        >
                          −
                        </button>
                        <span>{item.amountCartItem}</span>
                        <button
                          aria-label={`Agregar una unidad de ${item.nameProduct}`}
                          disabled={
                            busy || !item.active || item.amountCartItem >= item.stockProduct
                          }
                          onClick={() =>
                            mutate(() => api.updateItem(item.idCartItem, item.amountCartItem + 1))
                          }
                        >
                          +
                        </button>
                      </div>
                    )}
                    <button
                      className="text-button muted"
                      disabled={busy}
                      onClick={() => mutate(() => api.removeItem(item.idCartItem))}
                    >
                      <Icon name="trash" size={15} />
                      Quitar
                    </button>
                  </div>
                </div>
                <strong className="item-subtotal">{money(item.subtotal)}</strong>
              </article>
            ))}
            <button
              className="text-button danger"
              disabled={busy}
              onClick={() => {
                if (window.confirm('¿Querés vaciar todo el carrito?')) mutate(api.clearCart);
              }}
            >
              Vaciar carrito
            </button>
          </div>
          <aside className="summary">
            <h2>Tu compra</h2>
            <div className="summary-row">
              <span>Subtotal</span>
              <strong>{money(cart.total)}</strong>
            </div>
            <p className="muted">El envío se informa antes de crear el pedido.</p>
            <div className="summary-total">
              <span>Productos</span>
              <strong>{money(cart.total)}</strong>
            </div>
            {invalid && (
              <p className="stock-warning">
                Revisá la disponibilidad de tus productos para continuar.
              </p>
            )}
            {invalid || busy ? (
              <button className="button button-full" disabled>
                Continuar compra
              </button>
            ) : (
              <Link className="button button-full" to="/comprar">
                Continuar compra <Icon name="arrow" />
              </Link>
            )}
            <div className="summary-note">
              <Icon name="lock" size={16} />
              Después podrás pagar con Mercado Pago.
            </div>
          </aside>
        </div>
      )}
    </div>
  );
}
