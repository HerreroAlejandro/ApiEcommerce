import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { ErrorMessage, Field, Loading, PageTitle, SuccessMessage } from '../components/ui';

const deliveryLabels = { AVAILABLE: 'Disponible', USED: 'Descarga utilizada', REVOKED: 'Revocada' };
const orderLabels = { PENDING: 'Pendiente', CONFIRMED: 'Confirmado', SHIPPED: 'Enviado', DELIVERED: 'Entregado', CANCELED: 'Cancelado', EXPIRED: 'Vencido' };
const paymentLabels = { PENDING: 'Pendiente', PAID: 'Pagado', PARTIALLY_REFUNDED: 'Reembolso parcial', FAILED: 'Rechazado', REFUNDED: 'Reembolsado', REVIEW: 'En revisión', CHARGED_BACK: 'Contracargo' };
const when = (value) => value ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

export function AdminDigitalDeliveriesPage() {
  const [params] = useSearchParams();
  const [orderId, setOrderId] = useState(() => params.get('pedido') ?? '');
  const [order, setOrder] = useState(null);
  const [deliveries, setDeliveries] = useState(null);
  const [selected, setSelected] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');

  async function load(id = orderId) {
    const clean = String(id).trim();
    if (!/^\d+$/.test(clean)) {
      setError(new Error('Ingresá un número de pedido válido.'));
      return;
    }
    setLoading(true);
    setError(null);
    setMessage('');
    setSelected(null);
    try {
      const [detail, items] = await Promise.all([api.adminOrder(clean), api.adminDigitalDeliveries(clean)]);
      setOrder(detail);
      setDeliveries(items);
      setOrderId(clean);
    } catch (problem) {
      setError(problem);
      setOrder(null);
      setDeliveries(null);
    } finally { setLoading(false); }
  }

  async function reopen(event) {
    event.preventDefault();
    if (!selected) return;
    const confirming = selected.confirming;
    if (!confirming && !window.confirm('Esto vuelve a habilitar un intento de descarga para el cliente. ¿Querés continuar?')) return;
    const reason = new FormData(event.currentTarget).get('reason').trim();
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      if (confirming) await api.confirmDigitalDelivery(selected.id, reason);
      else await api.reopenDigitalDelivery(selected.id, reason);
      const success = confirming ? 'Se registró la entrega confirmada por el cliente.'
        : `Se rehabilitó la descarga de ${selected.productName}. El cliente tendrá otro intento.`;
      setSelected(null);
      await load(order.idOrder);
      setMessage(success);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  const canRestore = order && ['PAID', 'PARTIALLY_REFUNDED'].includes(order.paymentStatus) && !['CANCELED', 'EXPIRED'].includes(order.orderStatus);

  return <div className="container section admin-digital-deliveries">
    <PageTitle eyebrow="Administración" title="Entregas digitales">Consultá el estado de las descargas de una orden y rehabilitá un intento cuando sea necesario.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <form className="panel admin-digital-search" onSubmit={(event) => { event.preventDefault(); load(); }}>
      <Field label="Número de pedido" name="orderId" type="number" min="1" required value={orderId} onChange={(event) => setOrderId(event.target.value)} />
      <button className="button button-small" disabled={loading || busy}>{loading ? 'Buscando…' : 'Consultar entregas'}</button>
    </form>

    {loading && <Loading>Consultando entregas…</Loading>}
    {!loading && order && <>
      <section className="panel admin-digital-order">
        <div><span className="eyebrow">Pedido #{order.idOrder}</span><strong>{order.userEmail || 'Venta presencial'}</strong></div>
        <div><span>Pedido</span><strong>{orderLabels[order.orderStatus] || order.orderStatus}</strong></div>
        <div><span>Pago</span><strong>{paymentLabels[order.paymentStatus] || order.paymentStatus}</strong></div>
        <div><span>Total</span><strong>{money(order.totalOrder)}</strong></div>
        <Link className="text-button" to={`/admin/pedidos/${order.idOrder}`}>Ver pedido</Link>
      </section>

      {deliveries?.length ? <div className="admin-digital-list">{deliveries.map((delivery) => <article className="panel admin-digital-card" key={delivery.id}>
        <div className="admin-digital-main"><span className={`admin-status ${delivery.status === 'AVAILABLE' ? 'is-active' : ''}`}>{deliveryLabels[delivery.status] || delivery.status}</span><h2>{delivery.productName}</h2><span>Entrega #{delivery.id} · artículo #{delivery.orderItemId}</span></div>
        <dl className="admin-digital-data"><div><dt>Habilitada</dt><dd>{when(delivery.enabledAt)}</dd></div><div><dt>Intento más reciente</dt><dd>{when(delivery.attemptedAt)}</dd></div><div><dt>Revocada</dt><dd>{when(delivery.revokedAt)}</dd></div><div><dt>Intentos realizados</dt><dd>{delivery.attemptCount}</dd></div></dl>
        {delivery.status !== 'REVOKED' && (delivery.expired || delivery.status === 'USED') && canRestore && <button className="button button-outline button-small" disabled={busy} onClick={() => setSelected(delivery)}>Rehabilitar descarga</button>}
        {canRestore && delivery.status !== 'REVOKED' && delivery.attemptedAt && !delivery.firstDownloadedAt && (
          <button className="button button-outline button-small" disabled={busy} onClick={() => setSelected({ ...delivery, confirming: true })}>Registrar entrega</button>
        )}
      </article>)}</div> : <div className="panel admin-empty"><h2>No hay entregas digitales</h2><p className="muted">La orden no contiene descargas digitales habilitadas.</p></div>}
    </>}

    {selected && <div className="admin-modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null); }}><section className="panel admin-digital-modal" role="dialog" aria-modal="true" aria-labelledby="reopen-title">
      <div className="admin-panel-heading"><div><span className="eyebrow">Entrega #{selected.id}</span><h2 id="reopen-title">{selected.confirming ? 'Registrar entrega' : 'Rehabilitar descarga'}</h2></div><button className="text-button" onClick={() => setSelected(null)}>Cerrar</button></div>
      <p>{selected.confirming ? 'Confirmá solo si el cliente indicó que recibió el archivo.' : 'Se habilitará otro intento de descarga.'} <strong>{selected.productName}</strong>. La acción quedará registrada en el historial del pedido.</p>
      <form className="form-stack" onSubmit={reopen}><Field label="Motivo (obligatorio)" name="reason" required minLength={3} maxLength={500} autoFocus /><div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Guardando…' : 'Confirmar'}</button><button className="button button-outline button-small" type="button" onClick={() => setSelected(null)}>Cancelar</button></div></form>
    </section></div>}
  </div>;
}
