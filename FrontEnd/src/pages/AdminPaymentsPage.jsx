import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const reviewLabels = {
  NONE: 'Sin observaciones',
  AMOUNT_MISMATCH: 'Importe no coincide',
  CURRENCY_MISMATCH: 'Moneda no coincide',
  COLLECTOR_MISMATCH: 'Vendedor no coincide',
  MODE_MISMATCH: 'Entorno no coincide',
  LATE_APPROVAL: 'Aprobación tardía',
  DUPLICATE_PAYMENT: 'Pago duplicado',
  PARTIAL_REFUND: 'Reembolso parcial',
  CHARGEBACK: 'Contracargo',
  CHARGEBACK_LOST: 'Contracargo perdido',
  UNSUPPORTED_METHOD: 'Medio no admitido',
  INVALID_PROVIDER_STATE: 'Estado externo no válido',
};
const refundLabels = { REQUESTED: 'Solicitado', PROCESSING: 'En proceso', CONFIRMED: 'Confirmado', REJECTED: 'Rechazado' };
const when = (value) => value ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

function PaymentCard({ payment, selected, onClick }) {
  return <div className="admin-payment-row">
    <button type="button" className={`panel admin-payment-card ${selected ? 'is-selected' : ''}`} onClick={onClick}>
      <div><strong>Pago #{payment.id}</strong><span>{payment.providerPaymentId}</span></div>
      <div><strong>{money(payment.amount)}</strong><span>Reembolsado {money(payment.refundedAmount)}</span></div>
      <div><strong>{payment.providerStatus}</strong><span>{payment.paymentMethod || payment.paymentType || 'Medio no indicado'}</span></div>
      <small>{reviewLabels[payment.reviewReason] || payment.reviewReason}</small>
    </button>
    {payment.orderId && <Link className="button button-outline button-small admin-payment-order-link" to={`/admin/pedidos/${payment.orderId}`}>Pedido #{payment.orderId}</Link>}
  </div>;
}

export function AdminPaymentsPage() {
  const [mode, setMode] = useState('review');
  const [reviewPage, setReviewPage] = useState(0);
  const [review, setReview] = useState(null);
  const [orderIdInput, setOrderIdInput] = useState('');
  const [orderPayments, setOrderPayments] = useState(null);
  const [selected, setSelected] = useState(null);
  const [order, setOrder] = useState(null);
  const [refunds, setRefunds] = useState([]);
  const [detailsReady, setDetailsReady] = useState(false);
  const [refundAttempts, setRefundAttempts] = useState({});
  const [expandedRefundId, setExpandedRefundId] = useState(null);
  const [attemptPages, setAttemptPages] = useState({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [action, setAction] = useState(null);
  const [quantities, setQuantities] = useState({});

  const loadReview = useCallback(async () => {
    if (mode !== 'review') return;
    setLoading(true);
    setError(null);
    try { setReview(await api.adminReviewPayments(reviewPage)); }
    catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }, [mode, reviewPage]);

  useEffect(() => { loadReview(); }, [loadReview]);

  async function searchOrder(event) {
    event.preventDefault();
    const id = orderIdInput.trim();
    if (!/^\d+$/.test(id)) {
      setError(new Error('Ingresá un número de pedido válido.'));
      return;
    }
    setBusy(true);
    setError(null);
    setMessage('');
    setSelected(null);
    setOrder(null);
    setOrderPayments(null);
    setRefunds([]);
    setRefundAttempts({});
    setExpandedRefundId(null);
    setAttemptPages({});
    try {
      const [detail, payments] = await Promise.all([api.adminOrder(id), api.adminPayments(id)]);
      setOrder(detail);
      setOrderPayments(payments);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function selectPayment(payment, orderId = payment.orderId, refreshPayment = false) {
    setSelected(payment);
    setDetailsReady(false);
    setOrder(null);
    setRefunds([]);
    setRefundAttempts({});
    setExpandedRefundId(null);
    setAttemptPages({});
    setAction(null);
    setQuantities({});
    setError(null);
    setMessage('');
    setBusy(true);
    try {
      if (orderId) {
        const [detail, payments] = await Promise.all([
          api.adminOrder(orderId),
          refreshPayment ? api.adminPayments(orderId) : null,
        ]);
        setOrder(detail);
        if (payments) {
          const updated = payments.find((entry) => entry.id === payment.id);
          setSelected(updated ? { ...payment, ...updated } : null);
          setOrderPayments(payments);
        }
      }
      try {
        setRefunds(await api.adminPaymentRefundHistory(payment.id));
      } catch (problem) {
        if (problem.status !== 404) throw problem;
      }
      setDetailsReady(true);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function loadRefundAttempts(refundId, nextPage = 0) {
    if (!selected) return;
    setBusy(true);
    setError(null);
    try {
      const data = await api.adminRefundAttemptsForRefund(selected.id, refundId, nextPage);
      setRefundAttempts((current) => ({ ...current, [refundId]: data }));
      setAttemptPages((current) => ({ ...current, [refundId]: nextPage }));
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function toggleRefundAttempts(refundId) {
    if (expandedRefundId === refundId) {
      setExpandedRefundId(null);
      return;
    }
    setExpandedRefundId(refundId);
    if (!refundAttempts[refundId]) await loadRefundAttempts(refundId);
  }

  async function submitAction(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    const reason = values.reason?.trim();
    setBusy(true);
    setError(null);
    setMessage('');
    let successMessage = '';
    let paymentToRefresh = selected;
    try {
      if (action.kind === 'full') {
        if (!window.confirm(`Confirmá el reembolso total de ${money(Number(selected.amount) - Number(selected.refundedAmount || 0))}. Mercado Pago puede tardar en confirmar el resultado.`)) return;
        const result = await api.refundPayment(selected.id, reason);
        successMessage = `Solicitud de reembolso: ${refundLabels[result.status] || result.status}.`;
      } else if (action.kind === 'items') {
        const items = Object.entries(quantities)
          .filter(([, quantity]) => Number(quantity) > 0)
          .map(([orderItemId, quantity]) => ({ orderItemId: Number(orderItemId), quantity: Number(quantity) }));
        if (!items.length) throw new Error('Seleccioná al menos un artículo y una cantidad.');
        const result = await api.refundPaymentItems(selected.id, {
          reference: crypto.randomUUID(),
          reason,
          items,
        });
        successMessage = `Solicitud de reembolso parcial: ${refundLabels[result.status] || result.status}.`;
      } else if (action.kind === 'continue') {
        paymentToRefresh = await api.continueLatePayment(selected.id, reason);
        successMessage = 'Compra continuada. Se volvió a reservar el stock y quedó pendiente de preparación.';
      } else {
        const result = await api.retryPaymentRefund(selected.id, action.attemptId, reason);
        successMessage = `Nuevo intento de reembolso: ${refundLabels[result.status] || result.status}.`;
      }
      setAction(null);
      await selectPayment(paymentToRefresh, order?.idOrder || selected.orderId, true);
      setMessage(successMessage);
      if (mode === 'review') await loadReview();
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function syncProviderOrder(event) {
    event.preventDefault();
    const providerOrderId = new FormData(event.currentTarget).get('providerOrderId').trim();
    setBusy(true);
    setError(null);
    setMessage('');
    setSelected(null);
    setOrder(null);
    setOrderPayments(null);
    setRefunds([]);
    setRefundAttempts({});
    setExpandedRefundId(null);
    setAttemptPages({});
    setAction(null);
    try {
      const synced = await api.synchronizePaymentOrder(providerOrderId);
      let resultMessage = synced.length === 0
        ? 'Consulta completada. Mercado Pago no informó pagos para esta orden.'
        : `Sincronización completada. Se encontraron ${synced.length} ${synced.length === 1 ? 'pago' : 'pagos'}.`;
      const refreshedReview = await api.adminReviewPayments(reviewPage);
      setReview(refreshedReview);
      const orderId = synced.find((payment) => payment.orderId)?.orderId;
      if (orderId) {
        const [detail, orderPayments] = await Promise.all([
          api.adminOrder(orderId),
          api.adminPayments(orderId),
        ]);
        setMode('order');
        setOrderIdInput(String(orderId));
        setOrder(detail);
        setOrderPayments(orderPayments);
        if (synced[0]) await selectPayment(synced[0], orderId);
        if (detail.paymentStatus === 'PAID') {
          resultMessage = 'El pago ya está registrado y el pedido figura pagado.';
        } else if (detail.paymentStatus === 'REVIEW') {
          resultMessage = 'El pago quedó en revisión y requiere resolución administrativa.';
        } else if (detail.paymentStatus === 'PARTIALLY_REFUNDED') {
          resultMessage = 'El pago está registrado y tiene un reembolso parcial.';
        } else if (detail.paymentStatus === 'REFUNDED') {
          resultMessage = 'El pago está registrado como reembolsado.';
        } else if (detail.paymentStatus === 'FAILED') {
          resultMessage = 'La consulta terminó: el pago no fue aprobado.';
        } else if (detail.paymentStatus === 'PENDING') {
          resultMessage = 'La consulta terminó. El pedido todavía está pendiente de pago.';
        }
      }
      setMessage(resultMessage);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  // The backend returns refund history ordered newest first.
  const refund = refunds[0] || null;
  const hasRemaining = selected && Number(selected.amount) > Number(selected.refundedAmount || 0);
  const refundableProviderState = selected && ['approved', 'charged_back'].includes(selected.providerStatus);
  const eligibleReview = selected && ['NONE', 'LATE_APPROVAL', 'DUPLICATE_PAYMENT', 'PARTIAL_REFUND'].includes(selected.reviewReason);
  const refundCanStart = detailsReady && hasRemaining && refundableProviderState && eligibleReview
    && (!refund || (refund.status === 'CONFIRMED' && refund.itemized));
  const canRefundItems = order?.itemsOrder?.some(
    (item) => item.amountOrderItem > (item.refundRequestedQuantity ?? 0),
  );
  const canContinueLatePayment = detailsReady && selected?.reviewReason === 'LATE_APPROVAL'
    && selected.providerStatus === 'approved'
    && order?.orderStatus === 'EXPIRED'
    && order?.paymentStatus === 'REVIEW'
    && refunds.length === 0;
  const reviewRows = review?.content || [];
  const displayPayments = mode === 'review' ? reviewRows : (orderPayments || []);

  return <div className="container section admin-payments">
    <PageTitle eyebrow="Administración" title="Pagos y reembolsos">Consultá los pagos por pedido, revisá observaciones y gestioná reembolsos verificados.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <div className="admin-payment-top-grid">
      <section className="panel">
        <div className="admin-panel-heading"><div><span className="eyebrow">Consulta</span><h2>Pagos de un pedido</h2></div></div>
        <form className="admin-inline-form" onSubmit={searchOrder}><Field label="Número de pedido" name="orderId" type="number" min="1" required value={orderIdInput} onChange={(event) => setOrderIdInput(event.target.value)} /><button className="button button-small" disabled={busy}>Buscar</button></form>
      </section>
      <section className="panel">
        <div className="admin-panel-heading"><div><span className="eyebrow">Mercado Pago</span><h2>Sincronizar una orden</h2></div></div>
        <form className="admin-inline-form" onSubmit={syncProviderOrder}><Field label="ID externo (ORD…)" name="providerOrderId" pattern="ORD[A-Z0-9]{1,61}" title="Debe comenzar con ORD y contener letras o números" required maxLength={64} /><button className="button button-outline button-small" disabled={busy}>Consultar estado</button></form>
      </section>
    </div>

    <div className="admin-payment-mode"><button className={mode === 'review' ? 'tab active' : 'tab'} onClick={() => { setMode('review'); setSelected(null); setOrder(null); setError(null); }}>Pagos en revisión</button><button className={mode === 'order' ? 'tab active' : 'tab'} onClick={() => { setMode('order'); setSelected(null); setOrder(null); setError(null); }}>Pagos del pedido consultado</button></div>

    {mode === 'review' && (loading ? <Loading>Cargando pagos en revisión…</Loading> : reviewRows.length ? <div className="admin-payment-list">{reviewRows.map((payment) => <PaymentCard key={payment.id} payment={payment} selected={selected?.id === payment.id} onClick={() => selectPayment(payment)} />)}</div> : <div className="panel admin-empty"><h2>No hay pagos en revisión</h2><p className="muted">Los pagos que requieran atención aparecerán acá.</p></div>)}
    {mode === 'review' && review && <Pagination page={reviewPage} totalPages={review.totalPages || 0} onChange={setReviewPage} />}

    {mode === 'order' && order && <div className="panel admin-payment-order-summary"><Link to={`/admin/pedidos/${order.idOrder}`}>Pedido #{order.idOrder}</Link><span>{order.userEmail || 'Venta presencial'}</span><span>{money(order.totalOrder)}</span></div>}
    {mode === 'order' && orderPayments && (orderPayments.length ? <div className="admin-payment-list">{orderPayments.map((payment) => <PaymentCard key={payment.id} payment={payment} selected={selected?.id === payment.id} onClick={() => selectPayment(payment, order?.idOrder)} />)}</div> : <div className="panel admin-empty"><h2>El pedido no tiene pagos registrados</h2></div>)}
    {mode === 'order' && !orderPayments && <p className="muted">Ingresá un número de pedido para consultar sus pagos.</p>}

    {selected && <section className="panel admin-payment-detail">
      <div className="admin-panel-heading"><div><span className="eyebrow">Pago #{selected.id}{order?.idOrder ? ` · Pedido #${order.idOrder}` : selected.orderId ? ` · Pedido #${selected.orderId}` : ''}</span><h2>{money(selected.amount)} {selected.currency}</h2></div><span className={`admin-status ${selected.reviewReason === 'NONE' ? 'is-active' : ''}`}>{reviewLabels[selected.reviewReason] || selected.reviewReason}</span></div>
      {busy && <Loading>Actualizando información…</Loading>}
      <dl className="admin-payment-data"><div><dt>Estado Mercado Pago</dt><dd>{selected.providerStatus}{selected.providerStatusDetail ? ` · ${selected.providerStatusDetail}` : ''}</dd></div><div><dt>Pago externo</dt><dd>{selected.providerPaymentId}</dd></div><div><dt>Medio</dt><dd>{selected.paymentMethod || '—'}{selected.paymentType ? ` (${selected.paymentType})` : ''}</dd></div><div><dt>Importe devuelto</dt><dd>{money(selected.refundedAmount)}</dd></div><div><dt>Aprobado</dt><dd>{when(selected.approvedAt || selected.acceptedAt)}</dd></div><div><dt>Verificado</dt><dd>{when(selected.verifiedAt)}</dd></div><div><dt>Motivo revisión</dt><dd>{reviewLabels[selected.reviewReason] || selected.reviewReason}</dd></div><div><dt>Referencia externa</dt><dd>{selected.providerReferenceId || '—'}</dd></div></dl>

      {refunds.length > 0 && <section className="admin-refund-history"><div className="admin-panel-heading"><div><span className="eyebrow">Historial completo</span><h3>Reembolsos ({refunds.length})</h3></div></div>
        {refunds.map((entry, index) => {
          const attemptsForRefund = refundAttempts[entry.id];
          const isExpanded = expandedRefundId === entry.id;
          return <article className="admin-refund-history-card" key={entry.id}>
            <div className="admin-refund-history-heading"><div><strong>Reembolso {index + 1} · {refundLabels[entry.status] || entry.status}</strong><small>Solicitud {when(entry.requestedAt)} · {money(entry.amount)}{entry.itemized ? ' · Parcial por artículos' : ' · Total'}</small></div><button className="button button-outline button-small" disabled={busy} onClick={() => toggleRefundAttempts(entry.id)}>{isExpanded ? 'Ocultar intentos' : 'Ver intentos'}</button></div>
            <p className="admin-refund-reason">{entry.reason}</p>
            <div className="admin-refund-history-meta"><span>Solicitante #{entry.actorUserId ?? '—'}</span><span>Intentos: {entry.attemptNumber}</span>{entry.providerRefundId && <span>Referencia MP: {entry.providerRefundId}</span>}{entry.confirmedAt && <span>Confirmado: {when(entry.confirmedAt)}</span>}{entry.rejectedAt && <span>Rechazado: {when(entry.rejectedAt)}</span>}</div>
            {entry.rejectionReason && <p className="admin-inline-note">{entry.rejectionCode || 'Rechazo'}: {entry.rejectionReason}</p>}
            {entry.items?.length > 0 && <ul className="admin-refund-history-items">{entry.items.map((item) => <li key={item.orderItemId}>Artículo #{item.orderItemId}: {item.quantity} × {money(item.unitPrice)}</li>)}</ul>}
            {isExpanded && <div className="admin-refund-attempt-list"><h4>Intentos de este reembolso</h4>{!attemptsForRefund ? busy ? <Loading>Consultando intentos…</Loading> : <button className="text-button" onClick={() => loadRefundAttempts(entry.id)}>Reintentar consulta</button> : attemptsForRefund.content?.length ? attemptsForRefund.content.map((attempt) => <div className="admin-refund-attempt" key={attempt.id}><div><strong>Intento #{attempt.attemptNumber} · {refundLabels[attempt.status] || attempt.status}</strong><small>{when(attempt.requestedAt)} · Operador #{attempt.actorUserId ?? '—'}</small></div><p>{attempt.reason}</p>{attempt.previousAttemptId && <small>Reintenta el intento #{attempt.previousAttemptId}</small>}{attempt.providerRefundId && <small>Reembolso Mercado Pago: {attempt.providerRefundId}</small>}{attempt.confirmedAt && <small>Confirmado: {when(attempt.confirmedAt)}</small>}{attempt.rejectedAt && <small>Rechazado: {when(attempt.rejectedAt)}</small>}{attempt.rejectionReason && <p className="admin-inline-note">{attempt.rejectionCode || 'Rechazo'}: {attempt.rejectionReason}</p>}</div>) : <p className="muted">No hay intentos asociados a este reembolso.</p>}<Pagination page={attemptPages[entry.id] || 0} totalPages={attemptsForRefund?.totalPages || 0} onChange={(next) => loadRefundAttempts(entry.id, next)} /></div>}
          </article>;
        })}
      </section>}

      <div className="admin-actions admin-payment-actions">
        {canContinueLatePayment && <button className="button button-small" disabled={busy} onClick={() => setAction({ kind: 'continue', title: 'Continuar compra pagada' })}>Continuar compra</button>}
        {refundCanStart && <><button className="button button-small" disabled={busy} onClick={() => setAction({ kind: 'full', title: 'Reembolso total' })}>Reembolsar saldo disponible</button>{canRefundItems && <button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ kind: 'items', title: 'Reembolso por artículos' })}>Reembolso parcial por artículos</button>}</>}
        {refund?.status === 'REJECTED' && refund.currentAttemptId && <button className="button button-small" disabled={busy} onClick={() => setAction({ kind: 'retry', title: 'Reintentar reembolso', attemptId: refund.currentAttemptId })}>Reintentar rechazo verificado</button>}
        {order && <Link className="button button-outline button-small" to={`/admin/pedidos/${order.idOrder}`}>Abrir pedido</Link>}
      </div>
      {detailsReady && !refundCanStart && hasRemaining && <p className="admin-inline-note">El estado actual del pago requiere revisión antes de iniciar otro reembolso.</p>}

      {action && <form className="admin-payment-action-form" onSubmit={submitAction}><div className="admin-panel-heading"><h3>{action.title}</h3><button className="text-button" type="button" onClick={() => setAction(null)}>Cerrar</button></div>
        {action.kind === 'continue' && <p className="admin-inline-note">Se consultará el estado actual en Mercado Pago. Si sigue aprobado y hay stock para todos los productos físicos, el pedido volverá a PENDING y quedará pendiente de preparación. Si no alcanza el stock, seguirá vencido y deberá resolverse mediante reembolso.</p>}
        {action.kind === 'items' && order?.itemsOrder?.map((item) => {
          const available = Math.max(0, item.amountOrderItem - (item.refundRequestedQuantity ?? 0));
          return <div className="admin-refund-line" key={item.idOrderItem}><div><strong>{item.productName}</strong><small>#{item.idOrderItem} · {available} unidades reembolsables · {money(item.priceOrderItem)} por unidad</small></div><Field label="Cantidad" name={`quantity-${item.idOrderItem}`} type="number" min="0" max={available} step="1" value={quantities[item.idOrderItem] || ''} onChange={(event) => setQuantities((current) => ({ ...current, [item.idOrderItem]: event.target.value }))} /></div>;
        })}
        {action.kind === 'retry' && <p className="muted">Se creará un nuevo intento solo para el rechazo verificado #{action.attemptId}.</p>}
        <Field label="Motivo (obligatorio; queda auditado)" name="reason" required minLength={3} maxLength={500} />
        <div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Enviando…' : 'Confirmar solicitud'}</button><button type="button" className="button button-outline button-small" onClick={() => setAction(null)}>Cancelar</button></div>
      </form>}

    </section>}
  </div>;
}
