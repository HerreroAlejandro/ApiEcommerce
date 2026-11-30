import { useCallback, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useResource } from '../hooks/useResource';
import { api } from '../lib/api';
import { money } from '../lib/format';
import {
  Breadcrumb,
  ErrorMessage,
  Icon,
  Loading,
  ProductImage,
  ResourceError,
  SuccessMessage,
} from '../components/ui';

export function ProductPage() {
  const { id } = useParams();
  const load = useCallback((signal) => api.product(id, signal), [id]);
  const { data: product, loading, error, reload } = useResource(load);
  const { user } = useAuth();
  const { refresh } = useCart();
  const navigate = useNavigate();
  const [amount, setAmount] = useState(1);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState(null);
  const [added, setAdded] = useState(false);
  async function add() {
    if (!user) {
      navigate('/ingresar', { state: { from: `/productos/${id}` } });
      return;
    }
    setBusy(true);
    setProblem(null);
    setAdded(false);
    try {
      await api.addItem(product.idProduct, amount);
      refresh();
      setAdded(true);
    } catch (value) {
      setProblem(value);
    } finally {
      setBusy(false);
    }
  }
  if (loading) return <Loading>Cargando producto…</Loading>;
  if (error)
    return (
      <div className="container section">
        <ResourceError error={error} retry={reload} />
      </div>
    );
  const digital = product.type === 'DIGITAL';
  const unavailable = !digital && product.stockProduct !== null && product.stockProduct <= 0;
  return (
    <div className="container section">
      <Breadcrumb label={product.nameProduct} />
      <div className="product-detail">
        <ProductImage
          key={product.imageUrl}
          src={product.imageUrl}
          name={product.nameProduct}
          type={product.type}
        />
        <div className="product-info">
          <span className="eyebrow">{product.category}</span>
          <span className="badge">{digital ? 'Producto digital' : 'Producto físico'}</span>
          <h1>{product.nameProduct}</h1>
          <p className="detail-price">{money(product.priceProduct)}</p>
          <p className="product-description">{product.description}</p>
          <div className="availability">
            <span className={`status-dot ${unavailable ? 'unavailable' : ''}`} />
            {digital
              ? 'Disponible en formato digital'
              : unavailable
                ? 'Sin stock por el momento'
                : product.stockProduct != null
                  ? `${product.stockProduct} unidades disponibles`
                  : 'Stock sujeto a disponibilidad'}
          </div>
          <ErrorMessage error={problem} />
          <SuccessMessage>
            {added && (
              <>
                Agregado al carrito. <Link to="/carrito">Ver carrito</Link>
              </>
            )}
          </SuccessMessage>
          <div className="add-row">
            {!digital && (
              <label className="quantity-label">
                Cantidad
                <input
                  aria-label="Cantidad"
                  type="number"
                  min="1"
                  max={product.stockProduct || 1}
                  value={amount}
                  onChange={(event) => {
                    setAdded(false);
                    setAmount(Number(event.target.value));
                  }}
                />
              </label>
            )}
            <button
              className="button"
              disabled={
                busy ||
                unavailable ||
                !Number.isInteger(amount) ||
                amount < 1 ||
                (!digital && product.stockProduct != null && amount > product.stockProduct)
              }
              onClick={add}
            >
              <Icon name="bag" />
              {busy ? 'Agregando…' : 'Agregar al carrito'}
            </button>
          </div>
          <div className="product-promise">
            <Icon name={digital ? 'download' : 'box'} />
            <p>
              {digital
                ? 'Una unidad por producto digital. La descarga se habilita después de confirmar el pago y tiene un único intento.'
                : 'Ingresá tu dirección al finalizar la compra. Podés consultar el envío y seguimiento desde tus pedidos.'}
            </p>
          </div>
          <Link className="text-button" to="/">
            ← Seguir explorando
          </Link>
        </div>
      </div>
    </div>
  );
}
