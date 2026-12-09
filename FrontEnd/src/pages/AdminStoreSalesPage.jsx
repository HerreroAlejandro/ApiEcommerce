import { useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router';
import { ErrorMessage, Field, Loading, PageTitle, SuccessMessage } from '../components/ui';
import { useAuth } from '../context/AuthContext';
import { api } from '../lib/api';
import { dateTime, money, orderLabels, paymentLabels } from '../lib/format';

const newLine = () => ({ key: crypto.randomUUID(), productId: '', quantity: '1', product: null, productError: '', searchTerm: '', results: [], searching: false });
const amountInCents = (amount) => Math.round((Number(amount) || 0) * 100);
const formatCents = (cents) => (cents / 100).toFixed(2);

export function AdminStoreSalesPage() {
  const { token } = useAuth();
  const formRef = useRef(null);
  const pendingRequest = useRef(null);
  const [deliveryMethod, setDeliveryMethod] = useState('STORE_PICKUP');
  const [deliveredImmediately, setDeliveredImmediately] = useState(true);
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [items, setItems] = useState([newLine()]);
  const [shippingRate, setShippingRate] = useState(0);
  const [shippingLoading, setShippingLoading] = useState(false);
  const [shippingError, setShippingError] = useState(false);
  const [created, setCreated] = useState(null);
  const [lookupId, setLookupId] = useState('');
  const [refundOrder, setRefundOrder] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');

  const isAdmin = (() => {
    try {
      const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
      return payload.roles?.includes('ADMIN') || false;
    } catch { return false; }
  })();

  useEffect(() => {
    if (deliveryMethod !== 'SHIPPING') {
      setShippingRate(0);
      setShippingLoading(false);
      setShippingError(false);
      return;
    }
    const controller = new AbortController();
    setShippingLoading(true);
    setShippingError(false);
    api.shippingRate(controller.signal)
      .then((rate) => setShippingRate(Number(rate?.shippingCost || 0)))
      .catch((problem) => { if (!controller.signal.aborted) { setError(problem); setShippingError(true); } })
      .finally(() => { if (!controller.signal.aborted) setShippingLoading(false); });
    return () => controller.abort();
  }, [deliveryMethod]);

  const totalCents = useMemo(() => items.reduce((total, item) => {
    if (!item.product) return total;
    return total + amountInCents(item.product.priceProduct) * Math.max(0, Number(item.quantity) || 0);
  }, deliveryMethod === 'SHIPPING' ? amountInCents(shippingRate) : 0), [items, deliveryMethod, shippingRate]);

  function updateItem(key, updates) {
    setItems((current) => current.map((item) => item.key === key ? { ...item, ...updates } : item));
  }

  async function searchProducts(key) {
    const item = items.find((line) => line.key === key);
    const name = String(item?.searchTerm || '').trim();
    if (!name) {
      updateItem(key, { results: [], productError: 'Ingresá el nombre del producto para buscar.' });
      return;
    }
    updateItem(key, { searching: true, productError: '', results: [] });
    try {
      const result = await api.products({ name, type: 'PHYSICAL', inStock: true, page: 0, size: 8, sort: 'nameProduct,asc' });
      updateItem(key, {
        results: result.content || [],
        productError: result.content?.length ? '' : 'No hay productos físicos activos con stock que coincidan.',
      });
    } catch (problem) {
      updateItem(key, { results: [], productError: problem.message || 'No se pudo buscar productos.' });
    } finally {
      updateItem(key, { searching: false });
    }
  }

  async function selectProduct(key, productId) {
    const item = items.find((line) => line.key === key);
    if (!item) return;
    updateItem(key, { searching: true, productError: '', results: [] });
    try {
      const product = await api.adminProduct(productId);
      if (product.type !== 'PHYSICAL') throw new Error('Las ventas presenciales solo admiten productos físicos.');
      if (!product.active) throw new Error('El producto está desactivado.');
      if (Number(item.quantity) > Number(product.stockProduct)) throw new Error(`Stock disponible: ${product.stockProduct}.`);
      updateItem(key, { productId: String(product.idProduct), product, searchTerm: product.nameProduct, productError: '' });
    } catch (problem) {
      updateItem(key, { productId: '', product: null, productError: problem.message || 'No se pudo consultar el producto.' });
    } finally {
      updateItem(key, { searching: false });
    }
  }

  function clearProduct(key) {
    updateItem(key, { productId: '', product: null, productError: '', results: [], searchTerm: '' });
  }

  async function loadProduct(key) {
    const item = items.find((line) => line.key === key);
    const id = String(item?.productId || '').trim();
    if (!/^\d+$/.test(id)) {
      updateItem(key, { product: null, productError: id ? 'Seleccioná un producto de la búsqueda.' : '' });
      return null;
    }
    updateItem(key, { searching: true, productError: '' });
    try {
      const product = await api.adminProduct(id);
      if (product.type !== 'PHYSICAL') throw new Error('Las ventas presenciales solo admiten productos físicos.');
      if (!product.active) throw new Error('El producto está desactivado.');
      const quantity = Number(item.quantity) || 0;
      if (quantity > Number(product.stockProduct)) throw new Error(`Stock disponible: ${product.stockProduct}.`);
      updateItem(key, { product, productError: '' });
      return product;
    } catch (problem) {
      updateItem(key, { product: null, productError: problem.message || 'No se pudo consultar el producto.' });
      throw problem;
    } finally { updateItem(key, { searching: false }); }
  }

  function changeQuantity(key, value) {
    const quantity = Number(value);
    const item = items.find((line) => line.key === key);
    const exceeds = item?.product && quantity > Number(item.product.stockProduct);
    updateItem(key, { quantity: value, productError: exceeds ? `Stock disponible: ${item.product.stockProduct}.` : '' });
  }

  async function submitSale(event) {
    event.preventDefault();
    const form = new FormData(formRef.current);
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      const resolvedProducts = await Promise.all(items.map((item) => loadProduct(item.key)));
      if (resolvedProducts.some((product) => !product)) throw new Error('Revisá los productos y sus cantidades antes de registrar la venta.');
      if (new Set(items.map((item) => String(item.productId))).size !== items.length)
        throw new Error('Un producto aparece más de una vez. Agrupá la cantidad en una sola línea.');
      if (deliveryMethod === 'SHIPPING' && shippingLoading) throw new Error('Esperá a que se consulte el costo de envío.');
      if (deliveryMethod === 'SHIPPING' && shippingError) throw new Error('No se pudo consultar el costo de envío. Cambiá el tipo de entrega y volvé a seleccionar envío para reintentar.');
      if (deliveryMethod === 'SHIPPING' && !formRef.current.elements.recipientName.value.trim())
        throw new Error('Completá los datos de envío.');

      const body = {
        items: items.map((item) => ({ productId: Number(item.productId), quantity: Number(item.quantity) })),
        deliveryMethod,
        deliveredImmediately: deliveryMethod === 'STORE_PICKUP' && deliveredImmediately,
        customerName: String(form.get('customerName') || '').trim() || null,
        customerPhone: String(form.get('customerPhone') || '').trim() || null,
        paymentMethod: form.get('paymentMethod'),
        amountPaid: formatCents(totalCents),
        paymentReference: String(form.get('paymentReference') || '').trim() || null,
        reason: String(form.get('reason') || '').trim(),
      };
      if (deliveryMethod === 'SHIPPING') {
        body.shippingAddress = {
          recipientName: String(form.get('recipientName')).trim(),
          phone: String(form.get('shippingPhone')).trim(),
          street: String(form.get('street')).trim(),
          streetNumber: String(form.get('streetNumber')).trim(),
          apartment: String(form.get('apartment') || '').trim() || null,
          city: String(form.get('city')).trim(),
          region: String(form.get('region')).trim(),
          postalCode: String(form.get('postalCode')).trim(),
          countryCode: String(form.get('countryCode')).trim().toUpperCase(),
        };
      }

      const fingerprint = JSON.stringify(body);
      const reference = pendingRequest.current?.fingerprint === fingerprint
        ? pendingRequest.current.reference
        : crypto.randomUUID();
      pendingRequest.current = { fingerprint, reference };
      const result = await api.createStoreSale({ ...body, reference });
      pendingRequest.current = null;
      setCreated(result);
      setMessage(`Venta registrada como pedido #${result.idOrder}. El stock quedó actualizado.`);
      setItems([newLine()]);
      formRef.current.reset();
      setDeliveryMethod('STORE_PICKUP');
      setDeliveredImmediately(true);
      setPaymentMethod('CASH');
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function findRefundOrder(event) {
    event.preventDefault();
    setLoading(true);
    setError(null);
    setMessage('');
    setRefundOrder(null);
    try {
      const order = await api.adminOrder(lookupId.trim());
      if (order.salesChannel !== 'IN_STORE' || !order.storeSale)
        throw new Error('Ese pedido no corresponde a una venta presencial.');
      setRefundOrder(order);
    } catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }

  async function refund(event) {
    event.preventDefault();
    const reason = String(new FormData(event.currentTarget).get('reason') || '').trim();
    if (!refundOrder || !reason) return;
    if (!window.confirm(`¿Registrar el reembolso total de la venta presencial #${refundOrder.idOrder}?`)) return;
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      const updated = await api.refundStoreSale(refundOrder.idOrder, reason);
      setRefundOrder(updated);
      setMessage(`Se registró el reembolso de la venta #${updated.idOrder}.`);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  return <div className="container section admin-store-sales">
    <PageTitle eyebrow="Administración" title="Ventas presenciales">Registrá cobros realizados en el local. El backend valida precios y stock y conserva la venta en el historial.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <section className="panel admin-store-sale-create">
      <div className="admin-panel-heading"><div><span className="eyebrow">Nueva operación</span><h2>Registrar venta</h2></div></div>
      <form ref={formRef} className="form-stack" onSubmit={submitSale}>
        <div className="admin-store-sale-options">
          <label className="field"><span>Entrega</span><select className="input" value={deliveryMethod} onChange={(event) => setDeliveryMethod(event.target.value)}><option value="STORE_PICKUP">Retiro en local</option><option value="SHIPPING">Envío a domicilio</option></select></label>
          {deliveryMethod === 'STORE_PICKUP' && <label className="admin-checkbox"><input type="checkbox" checked={deliveredImmediately} onChange={(event) => setDeliveredImmediately(event.target.checked)} /><span>El cliente retira ahora</span></label>}
          {deliveryMethod === 'SHIPPING' && <p className="muted">Costo de envío: {shippingLoading ? 'consultando…' : money(shippingRate)}</p>}
        </div>

        <div className="admin-store-sale-lines-heading"><h3>Productos físicos</h3><button className="button button-outline button-small" type="button" onClick={() => setItems((current) => [...current, newLine()])}>Agregar producto</button></div>
        <div className="admin-store-sale-lines">{items.map((item, index) => <div className="admin-store-sale-line" key={item.key}>
          <div className="admin-store-product-search">
            <label className="field"><span>Buscar producto por nombre</span><input className="input" value={item.product ? item.product.nameProduct : item.searchTerm} placeholder="Ej.: Libro, auriculares…" disabled={item.searching || !!item.product} onChange={(event) => updateItem(item.key, { searchTerm: event.target.value, results: [], productError: '' })} onKeyDown={(event) => { if (event.key === 'Enter') { event.preventDefault(); searchProducts(item.key); } }} /></label>
            {item.product ? <button className="text-button" type="button" onClick={() => clearProduct(item.key)}>Cambiar</button> : <button className="button button-outline button-small" type="button" disabled={item.searching || !item.searchTerm.trim()} onClick={() => searchProducts(item.key)}>{item.searching ? 'Buscando…' : 'Buscar'}</button>}
            {item.results.length > 0 && <ul className="admin-store-product-results">{item.results.map((product) => <li key={product.idProduct}><button type="button" onClick={() => selectProduct(item.key, product.idProduct)}><span><strong>{product.nameProduct}</strong><small>{product.category}</small></span><span>{money(product.priceProduct)}</span></button></li>)}</ul>}
            {item.productError && <span className="danger-text">{item.productError}</span>}
          </div>
          <Field label="Cantidad" type="number" min="1" max="99999999" value={item.quantity} onChange={(event) => changeQuantity(item.key, event.target.value)} required />
          <div className="admin-store-line-info">{item.searching ? 'Consultando detalle y stock…' : item.product ? <><strong>{item.product.nameProduct}</strong><span>{money(item.product.priceProduct)} · stock {item.product.stockProduct}</span></> : <span className="muted">Seleccioná un resultado para ver precio y stock.</span>}</div>
          <button className="text-button danger-text" type="button" disabled={items.length === 1} onClick={() => setItems((current) => current.filter((line) => line.key !== item.key))}>Quitar línea</button>
          <span className="admin-store-line-subtotal">Subtotal: {item.product ? money(item.product.priceProduct * Number(item.quantity || 0)) : '—'}</span>
        </div>)}</div>

        {deliveryMethod === 'SHIPPING' && <fieldset className="admin-store-address"><legend>Dirección de entrega</legend><div className="admin-form-grid">
          <Field label="Nombre receptor" name="recipientName" required maxLength={100} /><Field label="Teléfono" name="shippingPhone" type="tel" required maxLength={25} />
          <Field label="Calle" name="street" required maxLength={120} /><Field label="Altura" name="streetNumber" required maxLength={20} />
          <Field label="Piso / departamento" name="apartment" maxLength={80} /><Field label="Ciudad" name="city" required maxLength={80} />
          <Field label="Provincia / región" name="region" required maxLength={80} /><Field label="Código postal" name="postalCode" required maxLength={20} />
          <Field label="País (2 letras)" name="countryCode" defaultValue="AR" required minLength={2} maxLength={2} />
        </div></fieldset>}

        {deliveryMethod === 'STORE_PICKUP' && !deliveredImmediately && <div className="admin-form-grid"><Field label="Nombre del cliente" name="customerName" required minLength={2} maxLength={100} /><Field label="Teléfono del cliente" name="customerPhone" type="tel" required maxLength={25} /></div>}
        {deliveryMethod === 'STORE_PICKUP' && deliveredImmediately && <div className="admin-form-grid"><Field label="Nombre del cliente (opcional)" name="customerName" maxLength={100} /><Field label="Teléfono (opcional)" name="customerPhone" type="tel" maxLength={25} /></div>}

        <div className="admin-store-payment-grid">
          <label className="field"><span>Medio de pago</span><select className="input" name="paymentMethod" value={paymentMethod} onChange={(event) => setPaymentMethod(event.target.value)}><option value="CASH">Efectivo</option><option value="CARD_TERMINAL">Tarjeta en terminal</option></select></label>
          <Field label="Importe cobrado" value={money(formatCents(totalCents))} readOnly hint="Se calcula con los precios actuales consultados." />
          <Field label={`Referencia de operación${paymentMethod === 'CARD_TERMINAL' ? ' (obligatoria)' : ' (opcional)'}`} name="paymentReference" maxLength={100} required={paymentMethod === 'CARD_TERMINAL'} />
        </div>
        <Field label="Motivo / nota de la venta" name="reason" required minLength={3} maxLength={500} />
        <button className="button button-small" disabled={busy || shippingLoading || shippingError || items.some((item) => !item.product || item.productError)}>{busy ? 'Registrando…' : 'Registrar venta presencial'}</button>
      </form>
    </section>

    {created && <section className="panel admin-store-sale-created"><div className="admin-panel-heading"><div><span className="eyebrow">Venta registrada</span><h2>Pedido #{created.idOrder}</h2></div><Link className="button button-outline button-small" to={`/admin/pedidos/${created.idOrder}`}>Abrir pedido</Link></div><div className="admin-cart-summary"><span><small>Pago</small><strong>{paymentLabels[created.paymentStatus] || created.paymentStatus}</strong></span><span><small>Estado</small><strong>{orderLabels[created.orderStatus] || created.orderStatus}</strong></span><span><small>Total</small><strong>{money(created.totalOrder)}</strong></span><span><small>Canal</small><strong>Presencial</strong></span></div></section>}

    <section className="panel admin-store-sale-refund">
      <div className="admin-panel-heading"><div><span className="eyebrow">Solo ADMIN</span><h2>Registrar reembolso de venta presencial</h2></div></div>
      {!isAdmin && <p className="muted">Tu rol puede registrar ventas, pero el backend reserva el reembolso de ventas presenciales para ADMIN.</p>}
      <form className="admin-store-refund-search" onSubmit={findRefundOrder}><Field label="Número de pedido" type="number" min="1" value={lookupId} onChange={(event) => setLookupId(event.target.value)} required /><button className="button button-outline button-small" disabled={!isAdmin || loading}>{loading ? 'Buscando…' : 'Buscar venta'}</button></form>
      {refundOrder && <div className="admin-store-refund-detail"><div className="admin-cart-summary"><span><small>Pedido</small><strong>#{refundOrder.idOrder}</strong></span><span><small>Pago</small><strong>{paymentLabels[refundOrder.paymentStatus] || refundOrder.paymentStatus}</strong></span><span><small>Estado</small><strong>{orderLabels[refundOrder.orderStatus] || refundOrder.orderStatus}</strong></span><span><small>Total</small><strong>{money(refundOrder.totalOrder)}</strong></span></div>{refundOrder.paymentStatus === 'PAID' && isAdmin && <form className="form-stack admin-store-refund-form" onSubmit={refund}><Field label="Motivo del reembolso total" name="reason" required minLength={3} maxLength={500} /><button className="button button-small" disabled={busy}>{busy ? 'Registrando…' : 'Registrar reembolso total'}</button><p className="muted">Si corresponde recibir físicamente los productos, registrá o eximí primero la devolución desde el panel de devoluciones.</p></form>}{refundOrder.paymentStatus === 'REFUNDED' && <p className="muted">Esta venta ya figura reembolsada.</p>}</div>}
    </section>
  </div>;
}
