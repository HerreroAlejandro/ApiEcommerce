import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api } from '../lib/api';
import { ReplacementShipments } from '../components/ReplacementShipments';
import { useAuth } from '../context/AuthContext';
import { dateTime, digitalDeliveryLabel, money, orderLabels, paymentLabels } from '../lib/format';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, ResourceError } from '../components/ui';

const deliveryLabels = { SHIPPING: 'Envío', STORE_PICKUP: 'Retiro en local', DIGITAL_DOWNLOAD: 'Descarga digital' };
const channelLabels = { ONLINE: 'Online', IN_STORE: 'Local' };

function Status({ value, labels }) {
  return <span className={`badge status-${value?.toLowerCase()}`}>{labels[value] || value || '—'}</span>;
}

export function AdminOrdersPage() {
  const [page, setPage] = useState(0);
  const [attentionPage, setAttentionPage] = useState(0);
  const [filters, setFilters] = useState({ email: '', status: '', paymentStatus: '', start: '', end: '' });
  const [applied, setApplied] = useState({});
  const [result, setResult] = useState(null);
  const [attention, setAttention] = useState(null);
  const [attentionLoading, setAttentionLoading] = useState(true);
  const [attentionError, setAttentionError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setResult(await api.adminOrders({ ...applied, page, size: 10, sort: 'purchaseDateOrder,desc' }));
    } catch (problem) {
      setError(problem);
    } finally {
      setLoading(false);
    }
  }, [applied, page]);

  useEffect(() => { load(); }, [load]);

  const loadAttention = useCallback(async () => {
    setAttentionLoading(true);
    setAttentionError(null);
    try {
      setAttention(await api.adminOrderActionQueue(attentionPage, 20));
    } catch (problem) {
      setAttentionError(problem);
    } finally {
      setAttentionLoading(false);
    }
  }, [attentionPage]);

  useEffect(() => { loadAttention(); }, [loadAttention]);

  function applyFilters(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setFilters(values);
    setApplied(Object.fromEntries(Object.entries(values).filter(([, value]) => value !== '')));
    setPage(0);
  }

  function clearFilters(event) {
    event.currentTarget.form.reset();
    setFilters({ email: '', status: '', paymentStatus: '', start: '', end: '' });
    setApplied({});
    setPage(0);
  }

  function nextAction(order) {
    if (order.paymentStatus === 'REVIEW') return 'Resolver pago en revision';
    if (order.orderStatus === 'PENDING') return 'Confirmar pedido';
    if (order.orderStatus === 'CONFIRMED') {
      if (order.deliveryMethod === 'SHIPPING') return 'Preparar y despachar';
      if (order.deliveryMethod === 'STORE_PICKUP') return 'Coordinar retiro';
      return 'Completar entrega digital';
    }
    return 'Confirmar entrega';
  }

  const orders = result?.content || [];
  return (
    <div className="container section admin-orders">
      <PageTitle eyebrow="Administracion" title="Pedidos">
        Consulta compras, pagos y entregas. Los cambios operativos quedan registrados en el historial.
      </PageTitle>
      <ErrorMessage error={error} />
      <section className="admin-attention" aria-labelledby="admin-attention-title">
        <div className="admin-attention-heading"><div><span className="eyebrow">Prioridad operativa</span><h2 id="admin-attention-title">Cola de trabajo</h2></div><button className="text-button" onClick={loadAttention} disabled={attentionLoading}>{attentionLoading ? 'Actualizando...' : 'Actualizar'}</button></div>
        <p className="muted admin-attention-description">Primero aparecen pagos en revision, incluidos cobros tardios en pedidos vencidos; luego pedidos por confirmar, preparar y entregar. Cancelados y entregados quedan fuera de esta cola.</p>
        {attentionError ? <p className="admin-inline-note">No se pudo cargar la cola operativa. Podes seguir usando los filtros de abajo.</p> : attentionLoading ? <Loading>Buscando pedidos...</Loading> : attention?.content?.length ? (
          <>
            <div className="admin-attention-list">
              {attention.content.map((order) => (
                <Link className="panel admin-attention-row" key={order.idOrder} to={`/admin/pedidos/${order.idOrder}`}>
                  <span className="admin-attention-action">{nextAction(order)}</span>
                  <span className="admin-attention-order"><strong>Pedido #{order.idOrder}</strong><small>{order.userEmail || `Usuario #${order.userId ?? '?'}`} | {dateTime(order.purchaseDateOrder)}</small></span>
                  <span className="admin-order-statuses">{order.paymentStatus !== 'REFUNDED' && <Status value={order.shipmentReturned ? 'SHIPMENT_RETURNED' : order.orderStatus} labels={{ ...orderLabels, SHIPMENT_RETURNED: 'Envío devuelto' }} />}<Status value={order.paymentStatus} labels={paymentLabels} /></span>
                  <strong>{money(order.totalOrder)}</strong>
                  <span className="admin-order-open">Abrir</span>
                </Link>
              ))}
            </div>
            <Pagination page={attentionPage} totalPages={attention.totalPages || 0} onChange={setAttentionPage} />
          </>
        ) : <div className="panel admin-empty"><p>No hay pedidos activos que requieran una accion ahora.</p></div>}
      </section>
      <form className="panel admin-order-filters" onSubmit={applyFilters}>
        <Field label="Correo del cliente" name="email" type="email" placeholder="cliente@correo.com" defaultValue={filters.email} maxLength={254} />
        <label className="field"><span>Estado del pedido</span><select className="input" name="status" defaultValue={filters.status}><option value="">Todos</option>{Object.entries(orderLabels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}</select></label>
        <label className="field"><span>Estado del pago</span><select className="input" name="paymentStatus" defaultValue={filters.paymentStatus}><option value="">Todos</option>{Object.entries(paymentLabels).map(([key, label]) => <option value={key} key={key}>{label}</option>)}</select></label>
        <Field label="Desde" name="start" type="datetime-local" defaultValue={filters.start} />
        <Field label="Hasta" name="end" type="datetime-local" defaultValue={filters.end} />
        <div className="admin-actions"><button className="button button-small">Filtrar</button><button className="button button-outline button-small" type="button" onClick={clearFilters}>Limpiar</button></div>
      </form>
      {loading ? <Loading>Cargando pedidos...</Loading> : error ? <ResourceError error={error} retry={load} /> : orders.length === 0 ? <div className="panel admin-empty"><h2>No hay pedidos para mostrar</h2><p className="muted">Proba cambiar los filtros.</p></div> : (
        <div className="admin-order-list">
          {orders.map((order) => (
            <Link className="panel admin-order-row" key={order.idOrder} to={`/admin/pedidos/${order.idOrder}`}>
              <div className="admin-order-heading"><strong>Pedido #{order.idOrder}</strong><span>{dateTime(order.purchaseDateOrder)}</span></div>
              <div className="admin-order-customer"><span>{order.userEmail || `Usuario #${order.userId ?? '?'}`}</span><small>{channelLabels[order.salesChannel] || order.salesChannel} ? {deliveryLabels[order.deliveryMethod] || order.deliveryMethod}</small></div>
              <div className="admin-order-statuses">{order.paymentStatus !== 'REFUNDED' && <Status value={order.shipmentReturned ? 'SHIPMENT_RETURNED' : order.orderStatus} labels={{ ...orderLabels, SHIPMENT_RETURNED: 'Envío devuelto' }} />}<Status value={order.paymentStatus} labels={paymentLabels} /></div>
              <strong className="admin-order-total">{money(order.totalOrder)}</strong>
              <span className="admin-order-open">Ver detalle ?</span>
            </Link>
          ))}
        </div>
      )}
      {result && !loading && <Pagination page={page} totalPages={result.totalPages || 0} onChange={setPage} />}
    </div>
  );
}

export function AdminOrderPage() {
  const { id } = useParams();
  const { token } = useAuth();
  const [order, setOrder] = useState(null);
  const [physicalReturn, setPhysicalReturn] = useState(null);
  const [digitalAccess, setDigitalAccess] = useState(null);
  const [history, setHistory] = useState(null);
  const [historyPage, setHistoryPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [form, setForm] = useState(null);
  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try { setOrder(await api.adminOrder(id)); }
    catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }, [id]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    if (String(order?.idOrder) !== id || !order.itemsOrder?.some((item) => item.productType === 'DIGITAL')) return;
    const controller = new AbortController();
    api.adminDigitalDeliveries(id, controller.signal)
      .then((deliveries) => setDigitalAccess({ order, deliveries }))
      .catch((error) => {
        if (!controller.signal.aborted) setDigitalAccess({ order, error });
      });
    return () => controller.abort();
  }, [id, order]);

  useEffect(() => {
    let active = true;
    setPhysicalReturn(null);
    if (order?.deliveryMethod === 'SHIPPING' && ['SHIPPED', 'DELIVERED'].includes(order.orderStatus)
        && String(order.idOrder) === id) {
      api.adminPhysicalReturn(id).then((result) => {
        if (active) setPhysicalReturn(result);
      }).catch(() => {
        if (active) setPhysicalReturn(null);
      });
    }
    return () => { active = false; };
  }, [id, order]);

  async function verifyPayment() {
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      await api.verifyOrderPayment(id);
      const updated = await api.adminOrder(id);
      setOrder(updated);
      setMessage(`Pago verificado. Estado actual: ${paymentLabels[updated.paymentStatus] || updated.paymentStatus}.`);
    } catch (problem) {
      setError(problem);
    } finally {
      setBusy(false);
    }
  }

  async function loadHistory(nextPage = 0) {
    setBusy(true);
    setError(null);
    try {
      setHistory(await api.adminOrderHistory(id, nextPage));
      setHistoryPage(nextPage);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function submit(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      if (form.kind === 'shipment') {
        await api.updateAdminShipment(id, {
          carrier: values.carrier.trim(),
          trackingNumber: values.trackingNumber.trim(),
          trackingUrl: values.trackingUrl.trim(),
          reason: values.reason.trim(),
        });
        setMessage('Se guardó la información de seguimiento.');
      } else if (form.kind === 'cancel') {
        await api.cancelAdminOrder(id, values.reason.trim());
        setMessage('Se canceló el pedido y el backend aplicó las reglas de inventario correspondientes.');
      } else {
        const reason = form.status === 'SHIPPED'
          ? 'Despacho registrado con el seguimiento cargado.'
          : values.reason.trim();
        await api.updateAdminOrderStatus(id, form.status, reason);
        setMessage(`El estado del pedido cambió a ${orderLabels[form.status] || form.status}.`);
      }
      setForm(null);
      await load();
      if (history) await loadHistory(historyPage);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  if (loading) return <div className="container section"><Loading>Consultando el pedido…</Loading></div>;
  if (error && !order) return <div className="container section"><ResourceError error={error} retry={load} /></div>;
  if (!order) return null;

  const paid = ['PAID', 'PARTIALLY_REFUNDED'].includes(order.paymentStatus);
  const shipping = order.deliveryMethod === 'SHIPPING';
  const digitalItems = order.itemsOrder?.filter((item) => item.productType === 'DIGITAL') ?? [];
  const mixed = shipping && digitalItems.length > 0;
  const physicalStatus = order.shipmentReturned ? 'SHIPMENT_RETURNED' : order.orderStatus;
  const physicalLabel = order.shipmentReturned ? 'Devuelto' : orderLabels[order.orderStatus];
  const access = digitalAccess?.order === order ? digitalAccess : null;
  const canCancel = ['PENDING', 'CONFIRMED'].includes(order.orderStatus) && ['PENDING', 'FAILED', 'REFUNDED'].includes(order.paymentStatus);
  let canCancelAsOperator = false;
  let canVerifyPayment = false;
  try {
    const payload = token && JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    canCancelAsOperator = payload?.roles?.some((role) => ['ADMIN', 'SUPPORT'].includes(role)) || false;
    canVerifyPayment = payload?.roles?.includes('ADMIN') || false;
  } catch {
    canCancelAsOperator = false;
  }
  const nextStatus = order.orderStatus === 'PENDING' && paid
    ? 'CONFIRMED'
    : order.orderStatus === 'CONFIRMED' && paid
      ? shipping ? 'SHIPPED' : 'DELIVERED'
      : order.orderStatus === 'SHIPPED' && paid
        ? 'DELIVERED'
        : null;
  const tracking = order.shipmentTracking;

  return (
    <div className="container section admin-order-detail-page">
      <Link className="text-button" to="/admin/pedidos">← Volver a pedidos</Link>
      <PageTitle eyebrow={`${channelLabels[order.salesChannel] || order.salesChannel} · ${deliveryLabels[order.deliveryMethod] || order.deliveryMethod}`} title={`Pedido #${order.idOrder}`} action={<button className="button button-outline button-small" onClick={load} disabled={busy}>Actualizar</button>}>
        Creado el {dateTime(order.purchaseDateOrder)}{order.expiresAt ? ` · Reserva hasta ${dateTime(order.expiresAt)}` : ''}
      </PageTitle>
      <ErrorMessage error={error} />
      {message && <div className="notice notice-success" role="status">{message}</div>}

      <div className="admin-order-detail-grid">
        <div className="stack">
          <section className="panel">
            <div className="admin-panel-heading"><div><span className="eyebrow">Estado</span><h2>Situación del pedido</h2></div></div>
            <div className="admin-order-statuses">
              {(mixed || order.paymentStatus !== 'REFUNDED') && <Status value={physicalStatus} labels={mixed
                ? { [physicalStatus]: `Envío físico · ${physicalLabel}` }
                : { ...orderLabels, SHIPMENT_RETURNED: 'Envío devuelto' }} />}
              <Status value={order.paymentStatus} labels={paymentLabels} />
            </div>
            <div className="admin-actions admin-order-controls">
              {canVerifyPayment && order.paymentVerificationAvailable && (
                <button type="button" className="button button-outline button-small" disabled={busy} onClick={verifyPayment}>Verificar pago con Mercado Pago</button>
              )}
              {!order.shipmentReturned && nextStatus && <button className="button button-small" disabled={busy} onClick={() => setForm({ kind: 'status', status: nextStatus, title: `Marcar como ${orderLabels[nextStatus]?.toLowerCase()}` })}>{orderLabels[nextStatus]}</button>}
              {canCancel && canCancelAsOperator && <button className="button button-outline button-small danger" disabled={busy} onClick={() => setForm({ kind: 'cancel', title: 'Cancelar pedido' })}>Cancelar pedido</button>}
              {!order.shipmentReturned && shipping && paid && ['CONFIRMED', 'SHIPPED'].includes(order.orderStatus) && <button className="button button-outline button-small" disabled={busy} onClick={() => setForm({ kind: 'shipment', title: 'Seguimiento del envío' })}>{tracking ? 'Actualizar seguimiento' : 'Cargar seguimiento'}</button>}
              <button className="button button-outline button-small" disabled={busy} onClick={() => loadHistory()}>Historial</button>
            </div>
            {order.paymentStatus === 'REVIEW' && <p className="admin-inline-note">El pago está en revisión. El backend impide avanzar o cancelar el pedido mientras se resuelve.</p>}
            {order.paymentStatus === 'CHARGED_BACK' && <p className="admin-inline-note">Pago con contracargo. La gestión del caso financiero se realiza desde el panel de contracargos.</p>}
          </section>

          {form && <section className="panel admin-editor"><div className="admin-panel-heading"><h2>{form.title}</h2><button className="text-button" onClick={() => setForm(null)}>Cerrar</button></div>
            <form className="form-stack" onSubmit={submit}>
              {form.kind === 'shipment' ? (
                <div className="admin-form-grid">
                  <Field label="Transportista" name="carrier" required maxLength={60} defaultValue={tracking?.carrier || ''} />
                  <Field
                    label="Número de seguimiento"
                    name="trackingNumber"
                    hint="Usá el código del transportista o una referencia interna si el envío es propio."
                    required
                    maxLength={80}
                    defaultValue={tracking?.trackingNumber || ''}
                  />
                  <Field label="URL de seguimiento (opcional)" name="trackingUrl" type="url" maxLength={200} defaultValue={tracking?.trackingUrl || ''} />
                  <Field label={tracking ? 'Motivo del cambio' : 'Nota del envío'} name="reason" required minLength={3} maxLength={500} />
                </div>
              ) : form.status !== 'SHIPPED' && (
                <Field label="Motivo (quedará en el historial)" name="reason" required minLength={3} maxLength={500} />
              )}
              <div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Guardando…' : 'Confirmar'}</button><button type="button" className="button button-outline button-small" onClick={() => setForm(null)}>Cancelar</button></div>
            </form>
          </section>}

          <section className="panel"><h2>Artículos del pedido</h2><div className="admin-order-items">{order.itemsOrder?.map((item) => <article className="admin-order-item" key={item.idOrderItem}><div><strong>{item.productName}</strong><small>Producto #{item.productId} · {item.amountOrderItem} unidades</small></div><div><strong>{money(item.subtotal)}</strong><small>Unitario {money(item.priceOrderItem)}</small></div><div><small>Para entregar: {item.fulfillmentQuantity}</small><small>Devueltas: {item.refundedQuantity} · canceladas: {item.canceledQuantity}</small></div></article>)}</div></section>
          {history && <section className="panel admin-history"><div className="admin-panel-heading"><h2>Historial administrativo</h2><button className="text-button" onClick={() => setHistory(null)}>Ocultar</button></div>{history.content?.length ? history.content.map((entry) => <article className="admin-history-entry" key={entry.id}><div><strong>{entry.action}: {entry.previousValue || '—'} → {entry.newValue || '—'}</strong><time>{dateTime(entry.createdAt)}</time></div><p>{entry.reason}</p><small>Operador #{entry.actorUserId ?? 'sistema'}</small></article>) : <p className="muted">No hay eventos en el historial.</p>}<Pagination page={historyPage} totalPages={history.totalPages || 0} onChange={loadHistory} /></section>}
        </div>

        <aside className="stack">
          {digitalItems.length > 0 && <section className="panel stack">
            <h2>Descargas digitales</h2>
            {!access && <p className="muted">Consultando descargas…</p>}
            <ErrorMessage error={access?.error} />
            {access?.deliveries && <dl className="admin-order-data">
              {digitalItems.map((item) => {
                const delivery = access.deliveries.find((entry) => entry.orderItemId === item.idOrderItem);
                return <div key={item.idOrderItem}>
                  <dt>{item.productName}</dt>
                  <dd>{digitalDeliveryLabel(delivery, order, item)}</dd>
                </div>;
              })}
            </dl>}
            <Link className="text-button" to={`/admin/descargas?pedido=${order.idOrder}`}>Gestionar descargas</Link>
          </section>}
          <section className="panel"><h2>Cliente</h2><dl className="admin-order-data"><div><dt>Correo</dt><dd>{order.userEmail || 'Venta presencial'}</dd></div><div><dt>ID de usuario</dt><dd>{order.userId ?? 'Sin cuenta asociada'}</dd></div></dl></section>
          <section className="panel"><h2>Totales</h2><dl className="admin-order-data"><div><dt>Productos</dt><dd>{money(order.itemsSubtotal)}</dd></div><div><dt>Envío</dt><dd>{money(order.shippingCost)}</dd></div><div className="admin-order-grand-total"><dt>Total</dt><dd>{money(order.totalOrder)}</dd></div></dl></section>
          {order.shippingAddress && <section className="panel"><h2>Dirección guardada</h2><address className="admin-address">{order.shippingAddress.recipientName}<br />{order.shippingAddress.street} {order.shippingAddress.streetNumber}{order.shippingAddress.apartment ? `, ${order.shippingAddress.apartment}` : ''}<br />{order.shippingAddress.city}, {order.shippingAddress.region} {order.shippingAddress.postalCode}<br />{order.shippingAddress.countryCode}<br />{order.shippingAddress.phone}</address></section>}
          {shipping && ['SHIPPED', 'DELIVERED'].includes(order.orderStatus) && (
            <ReplacementShipments key={order.idOrder} order={order} admin canManage={canVerifyPayment}
              receipt={physicalReturn?.orderId === order.idOrder ? physicalReturn : null} />
          )}
          {physicalReturn?.orderId === order.idOrder && <section className="panel">
            <h2>Devolución física</h2>
            <p>{{ REQUESTED: 'Solicitada', RECEIVED: 'Recepción confirmada', WAIVED: 'Excepción registrada' }[physicalReturn.status]}</p>
            <Link className="text-button" to="/admin/devoluciones">Ir a devoluciones</Link>
          </section>}
          {tracking && <section className="panel"><h2>Seguimiento</h2><dl className="admin-order-data"><div><dt>Transportista</dt><dd>{tracking.carrier}</dd></div><div><dt>Número</dt><dd>{tracking.trackingNumber}</dd></div><div><dt>Despachado</dt><dd>{dateTime(tracking.shippedAt)}</dd></div><div><dt>Entregado</dt><dd>{dateTime(tracking.deliveredAt)}</dd></div></dl>{tracking.trackingUrl && <a className="text-button" href={tracking.trackingUrl} target="_blank" rel="noreferrer">Abrir seguimiento externo ↗</a>}</section>}
          {order.storeSale && <section className="panel"><h2>Venta presencial</h2><dl className="admin-order-data"><div><dt>Referencia</dt><dd>{order.storeSale.reference}</dd></div><div><dt>Medio de pago</dt><dd>{order.storeSale.paymentMethod}</dd></div><div><dt>Referencia de pago</dt><dd>{order.storeSale.paymentReference || '—'}</dd></div><div><dt>Cliente</dt><dd>{order.storeSale.customerName || '—'}</dd></div><div><dt>Teléfono</dt><dd>{order.storeSale.customerPhone || '—'}</dd></div><div><dt>Cajero</dt><dd>{order.storeSale.cashierUserId ?? '—'}</dd></div><div><dt>Retirado</dt><dd>{dateTime(order.storeSale.deliveredAt)}</dd></div></dl></section>}
        </aside>
      </div>
    </div>
  );
}
