import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const statusLabels = { REQUESTED: 'Solicitada', RECEIVED: 'Recibida', WAIVED: 'Excepcion registrada' };
const orderStatusLabels = { SHIPPED: 'Enviada', DELIVERED: 'Entregada' };
const when = (value) => value ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

function isAdmin(token) {
  try { return JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).roles?.includes('ADMIN') || false; }
  catch { return false; }
}

export function AdminPhysicalReturnsPage() {
  const { token } = useAuth();
  const canManage = isAdmin(token || '');
  const [status, setStatus] = useState('REQUESTED');
  const [page, setPage] = useState(0);
  const [list, setList] = useState(null);
  const [selected, setSelected] = useState(null);
  const [order, setOrder] = useState(null);
  const [orderSearch, setOrderSearch] = useState('');
  const [lines, setLines] = useState({});
  const [action, setAction] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');

  const loadList = useCallback(async () => {
    setLoading(true);
    setError(null);
    try { setList(await api.adminPhysicalReturns(status, page)); }
    catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }, [status, page]);

  useEffect(() => { loadList(); }, [loadList]);

  async function openOrder(orderId) {
    setBusy(true);
    setError(null);
    setMessage('');
    setAction(null);
    setSelected(null);
    setOrder(null);
    try {
      const detail = await api.adminOrder(orderId);
      setOrder(detail);
      try { setSelected(await api.adminPhysicalReturn(orderId)); }
      catch (problem) {
        if (problem.status !== 404) throw problem;
        setSelected(null);
      }
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function refreshSelected() {
    if (!order) return;
    setSelected(await api.adminPhysicalReturn(order.idOrder));
    await loadList();
  }

  async function submitAction(event) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      if (action.kind === 'request') {
        setSelected(await api.requestPhysicalReturn(order.idOrder, values.reason.trim()));
        setMessage('Se abrió la solicitud de devolución física.');
      } else if (action.kind === 'waive') {
        setSelected(await api.waivePhysicalReturn(order.idOrder, values.reason.trim()));
        setMessage('Se registró la excepción administrativa.');
      } else {
      const items = order.itemsOrder.filter((item) => item.productType === 'PHYSICAL' && item.fulfillmentQuantity > 0).map((item) => ({
          orderItemId: item.idOrderItem,
          receivedQuantity: Number(values[`received-${item.idOrderItem}`] || 0),
          restockedQuantity: Number(values[`restocked-${item.idOrderItem}`] || 0),
        })).filter((item) => item.receivedQuantity > 0);
        if (!items.length) throw new Error('Indicá al menos una cantidad recibida.');
        setSelected(await api.receivePhysicalReturn(order.idOrder, { reason: values.reason.trim(), items }));
        setMessage('Se registraron las cantidades recibidas y las unidades devueltas al stock.');
      }
      setAction(null);
      await refreshSelected();
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  function beginReceive() {
    const existing = new Map((selected.items || []).map((line) => [line.orderItemId, line]));
    setLines(Object.fromEntries(order.itemsOrder.filter((item) => item.productType === 'PHYSICAL' && item.fulfillmentQuantity > 0).map((item) => {
      const prior = existing.get(item.idOrderItem);
      return [item.idOrderItem, {
        received: prior?.receivedQuantity || '',
        restocked: prior?.restockedQuantity || '',
        priorReceived: prior?.receivedQuantity || 0,
        priorRestocked: prior?.restockedQuantity || 0,
      }];
    })));
    setAction({ kind: 'receive', title: 'Registrar recepción de artículos' });
  }

  async function submitSearch(event) {
    event.preventDefault();
    const id = orderSearch.trim();
    if (!/^\d+$/.test(id)) { setError(new Error('Ingresá un número de pedido válido.')); return; }
    await openOrder(id);
  }

  const records = list?.content || [];
  const orderItems = (order?.itemsOrder || []).filter((item) => item.productType === 'PHYSICAL' && item.fulfillmentQuantity > 0);
  let returnBlockedReason = '';
  if (order && !['SHIPPED', 'DELIVERED'].includes(order.orderStatus)) {
    returnBlockedReason = 'El pedido debe estar enviado o entregado.';
  } else if (order && !['PAID', 'PARTIALLY_REFUNDED', 'CHARGED_BACK', 'REVIEW', 'REFUNDED'].includes(order.paymentStatus)) {
    returnBlockedReason = 'El estado del pago no permite abrir una devolución.';
  } else if (order && orderItems.length === 0) {
    returnBlockedReason = 'El pedido no muestra unidades físicas aptas para devolver.';
  }

  return <div className="container section admin-returns">
    <PageTitle eyebrow="Administración" title="Devoluciones físicas">Registrá solicitudes, recepción de artículos y cantidades que vuelven al stock.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <div className="admin-return-toolbar">
      <label className="field"><span>Estado de la devolución</span><select className="input" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }}><option value="">Todos</option><option value="REQUESTED">Solicitadas</option><option value="RECEIVED">Recibidas</option><option value="WAIVED">Excepción registrada</option></select></label>
      <form className="admin-inline-form" onSubmit={submitSearch}><Field label="Consultar pedido" name="orderId" type="number" min="1" value={orderSearch} onChange={(event) => setOrderSearch(event.target.value)} required /><button className="button button-small" disabled={busy}>Abrir pedido</button></form>
    </div>

    {loading ? <Loading>Cargando devoluciones…</Loading> : <div className="admin-return-layout">
      <section className="admin-return-list" aria-label="Solicitudes de devolución">
        {records.length ? records.map((record) => <button className={`panel admin-return-row ${selected?.id === record.id ? 'is-selected' : ''}`} key={record.id} onClick={() => openOrder(record.orderId)} disabled={busy}>
          <div><strong>Pedido #{record.orderId}</strong><span>Devolución #{record.id}</span></div><span className={`admin-status ${record.status === 'RECEIVED' ? 'is-active' : ''}`}>{statusLabels[record.status] || record.status}</span><small>Solicitada {when(record.requestedAt)}</small>
        </button>) : <div className="panel admin-empty"><h2>No hay devoluciones en este estado</h2><p className="muted">Podés consultar una orden para revisar o abrir una devolución.</p></div>}
        <Pagination page={page} totalPages={list?.totalPages || 0} onChange={setPage} />
      </section>

      {order ? <section className="panel admin-return-detail">
        <div className="admin-panel-heading"><div><span className="eyebrow">{order.salesChannel} · Pedido #{order.idOrder}</span><h2>{order.userEmail || 'Venta presencial'}</h2></div><Link className="text-button" to={`/admin/pedidos/${order.idOrder}`}>Ver pedido</Link></div>
        <div className="admin-return-order-summary"><span><strong>Estado:</strong> {orderStatusLabels[order.orderStatus] || order.orderStatus}</span><span><strong>Pago:</strong> {order.paymentStatus}</span><span><strong>Entrega:</strong> {order.deliveryMethod}</span><span><strong>Total:</strong> {money(order.totalOrder)}</span></div>
        {selected ? <>
          <div className="admin-return-case-heading"><h3>Devolución #{selected.id}</h3><span className={`admin-status ${selected.status === 'RECEIVED' ? 'is-active' : ''}`}>{statusLabels[selected.status] || selected.status}</span></div>
          <dl className="admin-return-data"><div><dt>Motivo</dt><dd>{selected.reason}</dd></div><div><dt>Solicitada</dt><dd>{when(selected.requestedAt)} · usuario #{selected.requestedBy}</dd></div><div><dt>Resolución</dt><dd>{selected.resolutionReason || 'Pendiente'}</dd></div><div><dt>Resuelta</dt><dd>{when(selected.resolvedAt)}{selected.resolvedBy ? ` · operador #${selected.resolvedBy}` : ''}</dd></div></dl>
          {selected.items?.length > 0 && <div className="admin-return-items"><h3>Artículos recibidos</h3>{selected.items.map((line) => { const item = orderItems.find((entry) => entry.idOrderItem === line.orderItemId); return <div key={line.orderItemId}><span>{item?.productName || `Artículo #${line.orderItemId}`}</span><span>Recibidas: {line.receivedQuantity}</span><span>Al stock: {line.restockedQuantity}</span></div>; })}</div>}
        </> : <div className="admin-inline-note">No hay una solicitud registrada para este pedido.</div>}

        {canManage && <div className="admin-actions admin-return-actions">
          {!selected && !returnBlockedReason && <button className="button button-small" disabled={busy || Boolean(error)} onClick={() => setAction({ kind: 'request', title: 'Abrir solicitud de devolución' })}>Abrir devolución</button>}
          {!selected && returnBlockedReason && <p className="admin-inline-note">{returnBlockedReason}</p>}
          {selected?.status === 'REQUESTED' && <button className="button button-small" disabled={busy} onClick={beginReceive}>Registrar recepción</button>}
          {selected?.status === 'REQUESTED' && <button className="button button-outline button-small" disabled={busy} onClick={() => setAction({ kind: 'waive', title: 'Registrar excepción administrativa' })}>Registrar excepción</button>}
        </div>}
        {!canManage && <p className="admin-inline-note">SUPPORT puede consultar devoluciones. Su creación y resolución requieren ADMIN.</p>}

        {action && <form className="admin-user-action-form" onSubmit={submitAction}>
          <div className="admin-panel-heading"><h3>{action.title}</h3><button className="text-button" type="button" onClick={() => setAction(null)}>Cerrar</button></div>
          {action.kind === 'receive' && <><p className="muted">Indicá cuántas unidades llegaron y cuántas vuelven al stock. Al confirmar, se cierra la recepción de esta devolución.</p>{orderItems.map((item) => {
            const state = lines[item.idOrderItem] || {};
            return <div className="admin-return-receive-line" key={item.idOrderItem}><div><strong>{item.productName}</strong><small>#{item.idOrderItem} · entregadas: {item.fulfillmentQuantity}</small></div><Field label="Recibidas acumuladas" name={`received-${item.idOrderItem}`} type="number" min={state.priorReceived || 0} max={item.fulfillmentQuantity} step="1" value={state.received} onChange={(event) => setLines((current) => ({ ...current, [item.idOrderItem]: { ...current[item.idOrderItem], received: event.target.value } }))} /><Field label="Al stock acumulado" name={`restocked-${item.idOrderItem}`} type="number" min={state.priorRestocked || 0} max={state.received || item.fulfillmentQuantity} step="1" value={state.restocked} onChange={(event) => setLines((current) => ({ ...current, [item.idOrderItem]: { ...current[item.idOrderItem], restocked: event.target.value } }))} /></div>;
          })}</>}
          <Field label={action.kind === 'request' ? 'Motivo de apertura' : action.kind === 'waive' ? 'Motivo de la excepción' : 'Motivo de recepción'} name="reason" required minLength={3} maxLength={500} />
          <div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Guardando…' : 'Confirmar'}</button><button className="button button-outline button-small" type="button" onClick={() => setAction(null)}>Cancelar</button></div>
        </form>}
      </section> : <aside className="panel admin-user-placeholder"><h2>Detalle de devolución</h2><p className="muted">Elegí una devolución o ingresá el número de pedido para consultar su estado.</p></aside>}
    </div>}
  </div>;
}
