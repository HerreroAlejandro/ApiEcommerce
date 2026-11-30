import { useEffect, useState } from 'react';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const dateTime = (value) => value
  ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
  : '—';

export function AdminCartsPage() {
  const [filters, setFilters] = useState({ minTotal: '', maxTotal: '', active: '', productId: '', minProductQuantity: '' });
  const [page, setPage] = useState(0);
  const [results, setResults] = useState({ content: [], totalPages: 0, totalElements: 0 });
  const [detail, setDetail] = useState(null);
  const [history, setHistory] = useState(null);
  const [historyPage, setHistoryPage] = useState(0);
  const [lookup, setLookup] = useState({ kind: 'cart', value: '' });
  const [dateRange, setDateRange] = useState({ start: '', end: '' });
  const [modal, setModal] = useState(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');

  async function loadList(nextPage = page, nextFilters = filters) {
    setLoading(true);
    setError(null);
    setMessage('');
    setDetail(null);
    setHistory(null);
    try {
      const data = await api.adminCarts({ ...nextFilters, page: nextPage, size: 10, sort: 'idCart,desc' });
      setResults(data || { content: [], totalPages: 0, totalElements: 0 });
      setPage(nextPage);
    } catch (problem) {
      setError(problem);
      setResults({ content: [], totalPages: 0, totalElements: 0 });
    } finally { setLoading(false); }
  }

  useEffect(() => { loadList(0); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  async function showDetail(id) {
    setLoading(true);
    setError(null);
    setHistory(null);
    try {
      setDetail(await api.adminCart(id));
    } catch (problem) { setDetail(null); setError(problem); }
    finally { setLoading(false); }
  }

  async function searchLookup(event) {
    event.preventDefault();
    const value = lookup.value.trim();
    if (!value) return;
    setLoading(true);
    setError(null);
    setMessage('');
    setDetail(null);
    setHistory(null);
    try {
      const cart = lookup.kind === 'cart'
        ? await api.adminCart(value)
        : lookup.kind === 'user'
          ? await api.adminCartByUserId(value)
          : await api.adminCartByUserEmail(value);
      setDetail(cart);
    } catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }

  async function searchDates(event) {
    event.preventDefault();
    if (!dateRange.start || !dateRange.end) return;
    setLoading(true);
    setError(null);
    setDetail(null);
    setHistory(null);
    try {
      const content = await api.adminCartsByDateRange(dateRange.start, dateRange.end);
      setResults({ content: content || [], totalPages: 1, totalElements: content?.length || 0 });
      setPage(0);
      setMessage(`${content?.length || 0} carrito(s) en el rango indicado.`);
    } catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }

  async function showHistory(cartId, nextPage = 0) {
    setError(null);
    try {
      const data = await api.adminCartHistory(cartId, nextPage, 20);
      setHistory(data);
      setHistoryPage(nextPage);
    } catch (problem) { setError(problem); }
  }

  async function submitAction(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const reason = String(data.get('reason') || '').trim();
    if (!reason) return;
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      if (modal.type === 'cart-state') await api.setAdminCartActive(detail.idCart, modal.active, reason);
      if (modal.type === 'cart-delete') await api.deleteAdminCart(detail.idCart, reason);
      if (modal.type === 'cart-clear') await api.clearAdminCart(detail.idCart, reason);
      if (modal.type === 'item-add') {
        await api.addAdminCartItem({ userId: Number(data.get('userId')), productId: Number(data.get('productId')), amount: Number(data.get('amount')), reason });
      }
      if (modal.type === 'item-amount') {
        const amount = Number(data.get('amount'));
        if (modal.action === 'set') await api.updateAdminCartItemAmount(modal.item.idCartItem, amount, reason);
        else await api.adjustAdminCartItemAmount(modal.item.idCartItem, modal.action, amount, reason);
      }
      if (modal.type === 'item-remove') await api.removeAdminCartItem(modal.item.idCartItem, reason);
      const success = modal.type === 'cart-delete' ? `Se eliminó el carrito #${detail.idCart}.` : 'El cambio administrativo se guardó.';
      const cartId = detail.idCart;
      const removedCart = modal.type === 'cart-delete';
      setModal(null);
      if (removedCart) {
        setDetail(null);
        await loadList(0);
      } else {
        await showDetail(cartId);
        if (history) await showHistory(cartId, historyPage);
      }
      setMessage(success);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  const items = detail?.itemsCart || [];

  return <div className="container section admin-carts-page">
    <PageTitle eyebrow="Administración" title="Carritos">Buscá carritos, revisá sus artículos e historial, y aplicá cambios administrativos con motivo.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <section className="panel admin-cart-searches">
      <form className="admin-cart-lookup" onSubmit={searchLookup}>
        <label className="field"><span>Buscar por</span><select className="input" value={lookup.kind} onChange={(event) => setLookup({ ...lookup, kind: event.target.value })}><option value="cart">ID de carrito</option><option value="user">ID de usuario</option><option value="email">Correo del usuario</option></select></label>
        <Field label={lookup.kind === 'email' ? 'Correo' : lookup.kind === 'user' ? 'ID de usuario' : 'ID de carrito'} type={lookup.kind === 'email' ? 'email' : 'number'} min="1" value={lookup.value} onChange={(event) => setLookup({ ...lookup, value: event.target.value })} required />
        <button className="button button-small" disabled={loading}>Buscar</button>
      </form>
      <form className="admin-cart-lookup" onSubmit={searchDates}>
        <Field label="Desde" type="date" value={dateRange.start} onChange={(event) => setDateRange({ ...dateRange, start: event.target.value })} required />
        <Field label="Hasta" type="date" value={dateRange.end} onChange={(event) => setDateRange({ ...dateRange, end: event.target.value })} required />
        <button className="button button-outline button-small" disabled={loading}>Buscar por fecha</button>
      </form>
    </section>

    <section className="panel admin-cart-filter-panel">
      <div className="admin-panel-heading"><div><span className="eyebrow">Listado</span><h2>Filtrar carritos</h2></div><span className="muted">{results.totalElements || 0} resultados</span></div>
      <form className="admin-cart-filters" onSubmit={(event) => { event.preventDefault(); loadList(0); }}>
        <Field label="Total mínimo" type="number" min="0" step="0.01" value={filters.minTotal} onChange={(event) => setFilters({ ...filters, minTotal: event.target.value })} />
        <Field label="Total máximo" type="number" min="0" step="0.01" value={filters.maxTotal} onChange={(event) => setFilters({ ...filters, maxTotal: event.target.value })} />
        <label className="field"><span>Estado</span><select className="input" value={filters.active} onChange={(event) => setFilters({ ...filters, active: event.target.value })}><option value="">Todos</option><option value="true">Activos</option><option value="false">Deshabilitados</option></select></label>
        <Field label="ID de producto" type="number" min="1" value={filters.productId} onChange={(event) => setFilters({ ...filters, productId: event.target.value })} />
        <Field label="Cantidad mínima del producto" type="number" min="1" value={filters.minProductQuantity} onChange={(event) => setFilters({ ...filters, minProductQuantity: event.target.value })} />
        <div className="admin-actions"><button className="button button-small" disabled={loading}>Aplicar filtros</button><button className="button button-outline button-small" type="button" onClick={() => { const clean = { minTotal: '', maxTotal: '', active: '', productId: '', minProductQuantity: '' }; setFilters(clean); loadList(0, clean); }}>Limpiar</button></div>
      </form>
    </section>

    {loading && <Loading>Consultando carritos…</Loading>}
    {!loading && results.content?.length > 0 && <section className="admin-cart-list" aria-label="Resultados de carritos">
      {results.content.map((cart) => <button className={`panel admin-cart-row ${detail?.idCart === cart.idCart ? 'is-selected' : ''}`} key={cart.idCart} onClick={() => showDetail(cart.idCart)}>
        <span><small>Carrito</small><strong>#{cart.idCart}</strong></span><span><small>Usuario</small><strong>{cart.userId ?? '—'}</strong></span><span><small>Creado</small><strong>{cart.creationDate || '—'}</strong></span><span><small>Artículos</small><strong>{cart.itemCount}</strong></span><span><small>Total actual</small><strong>{money(cart.total)}</strong></span><span className={`admin-status ${cart.active ? 'is-active' : ''}`}>{cart.active ? 'Activo' : 'Deshabilitado'}</span>
      </button>)}
      <Pagination page={page} totalPages={results.totalPages || 0} onChange={(next) => loadList(next)} />
    </section>}
    {!loading && !detail && results.content?.length === 0 && <div className="panel admin-empty"><h2>No se encontraron carritos</h2><p className="muted">Probá otros filtros o una búsqueda por usuario, carrito o fecha.</p></div>}

    {detail && <section className="panel admin-cart-detail">
      <div className="admin-panel-heading"><div><span className="eyebrow">Carrito #{detail.idCart}</span><h2>{detail.active ? 'Activo' : 'Deshabilitado'}</h2></div><div className="admin-actions">
        <button className="button button-outline button-small" onClick={() => setModal({ type: 'cart-state', active: !detail.active })}>{detail.active ? 'Deshabilitar' : 'Habilitar'}</button>
        <button className="button button-outline button-small" onClick={() => setModal({ type: 'cart-clear' })} disabled={!items.length}>Vaciar carrito</button>
        <button className="button button-danger button-small" onClick={() => setModal({ type: 'cart-delete' })}>Eliminar carrito</button>
      </div></div>
      <div className="admin-cart-summary"><span><small>Usuario</small><strong>{detail.userId ?? 'Sin usuario'}</strong></span><span><small>Creado</small><strong>{detail.creationDate || '—'}</strong></span><span><small>Unidades</small><strong>{detail.itemCount}</strong></span><span><small>Total actual</small><strong>{money(detail.total)}</strong></span></div>
      <div className="admin-cart-items-heading"><h3>Artículos ({items.length})</h3><button className="button button-small" onClick={() => setModal({ type: 'item-add' })}>Agregar artículo</button></div>
      {items.length ? <div className="admin-cart-items">{items.map((item) => <article className="admin-cart-item" key={item.idCartItem}>
        <div><strong>{item.nameProduct}</strong><small>Producto #{item.productId} · Artículo #{item.idCartItem}</small></div><span>{item.amountCartItem} u.</span><span>{money(item.priceProduct)} c/u</span><strong>{money(item.subtotal)}</strong><div className="admin-actions"><button className="text-button" onClick={() => setModal({ type: 'item-amount', action: 'decrease', item })}>− Restar</button><button className="text-button" onClick={() => setModal({ type: 'item-amount', action: 'increase', item })}>+ Sumar</button><button className="text-button" onClick={() => setModal({ type: 'item-amount', action: 'set', item })}>Fijar cantidad</button><button className="text-button danger-text" onClick={() => setModal({ type: 'item-remove', item })}>Quitar</button></div>
      </article>)}</div> : <p className="muted">Este carrito no tiene artículos.</p>}
      <div className="admin-cart-history-heading"><h3>Historial administrativo</h3><button className="button button-outline button-small" onClick={() => showHistory(detail.idCart)}>Consultar historial</button></div>
      {history && <>
        {history.content?.length ? <div className="admin-cart-history">{history.content.map((entry) => <article key={entry.id}><div><strong>{entry.action}</strong><small>{dateTime(entry.createdAt)} · Operador #{entry.actorUserId ?? '—'}{entry.productId ? ` · Producto #${entry.productId}` : ''}</small></div><span>{entry.previousAmount} → {entry.newAmount}</span><p>{entry.reason}</p></article>)}</div> : <p className="muted">No hay movimientos registrados para este carrito.</p>}
        <Pagination page={historyPage} totalPages={history.totalPages || 0} onChange={(next) => showHistory(detail.idCart, next)} />
      </>}
    </section>}

    {modal && <div className="admin-modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) setModal(null); }}><section className="panel admin-cart-modal" role="dialog" aria-modal="true" aria-labelledby="cart-modal-title">
      <div className="admin-panel-heading"><div><span className="eyebrow">{detail ? `Carrito #${detail.idCart}` : 'Operación administrativa'}</span><h2 id="cart-modal-title">{modal.type === 'cart-state' ? (modal.active ? 'Habilitar carrito' : 'Deshabilitar carrito') : modal.type === 'cart-delete' ? 'Eliminar carrito' : modal.type === 'cart-clear' ? 'Vaciar carrito' : modal.type === 'item-add' ? 'Agregar artículo al carrito de un usuario' : modal.type === 'item-remove' ? 'Quitar artículo' : modal.action === 'set' ? 'Fijar cantidad' : modal.action === 'increase' ? 'Sumar unidades' : 'Restar unidades'}</h2></div><button className="text-button" type="button" disabled={busy} onClick={() => setModal(null)}>Cerrar</button></div>
      <form className="form-stack" onSubmit={submitAction}>
        {modal.type === 'item-add' && <div className="admin-cart-add-fields"><Field label="ID de usuario" name="userId" type="number" min="1" required /><Field label="ID de producto" name="productId" type="number" min="1" required /><Field label="Cantidad" name="amount" type="number" min="1" max="99999999" defaultValue="1" required /></div>}
        {modal.type === 'item-amount' && <Field label={modal.action === 'set' ? 'Cantidad final' : 'Unidades a modificar'} name="amount" type="number" min="1" max="99999999" defaultValue={modal.action === 'set' ? modal.item.amountCartItem : 1} required hint={modal.action === 'set' ? 'Se reemplazará la cantidad actual.' : 'Ingresá una cantidad positiva.'} />}
        {modal.type === 'cart-delete' && <p>Se eliminarán el carrito y sus artículos. La acción quedará registrada en auditoría.</p>}
        {modal.type === 'cart-clear' && <p>Se quitarán todos los artículos del carrito. La acción quedará registrada en auditoría.</p>}
        {modal.type === 'item-remove' && <p>Se quitará <strong>{modal.item.nameProduct}</strong> del carrito.</p>}
        <Field label="Motivo (obligatorio)" name="reason" minLength={3} maxLength={500} required autoFocus />
        <div className="admin-actions"><button className={`button button-small ${modal.type === 'cart-delete' || modal.type === 'item-remove' ? 'button-danger' : ''}`} disabled={busy}>{busy ? 'Guardando…' : 'Confirmar'}</button><button className="button button-outline button-small" type="button" disabled={busy} onClick={() => setModal(null)}>Cancelar</button></div>
      </form>
    </section></div>}
  </div>;
}
