import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../lib/api';
import { money } from '../lib/format';
import { useAuth } from '../context/AuthContext';
import { ErrorMessage, Field, Loading, PageTitle, Pagination, SuccessMessage } from '../components/ui';

const resolutionLabels = { OPEN: 'Abierto', WON: 'Resuelto a favor', LOST: 'Resuelto en contra' };
const when = (value) => value ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

function isAdmin(token) {
  try {
    const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    return payload.roles?.includes('ADMIN') || false;
  } catch { return false; }
}

export function AdminChargebacksPage() {
  const { token } = useAuth();
  const canManage = isAdmin(token || '');
  const [resolution, setResolution] = useState('OPEN');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [selected, setSelected] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [message, setMessage] = useState('');
  const [noteOpen, setNoteOpen] = useState(false);

  const loadCases = useCallback(async () => {
    setLoading(true);
    setError(null);
    try { setResult(await api.adminChargebacks(resolution, page)); }
    catch (problem) { setError(problem); }
    finally { setLoading(false); }
  }, [resolution, page]);

  useEffect(() => { loadCases(); }, [loadCases]);

  async function openCase(id) {
    setBusy(true);
    setError(null);
    setMessage('');
    setNoteOpen(false);
    try { setSelected(await api.adminChargeback(id)); }
    catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function synchronize() {
    if (!selected || !window.confirm('Se consultará el estado verificado del caso en Mercado Pago. ¿Continuar?')) return;
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      setSelected(await api.synchronizeChargeback(selected.id));
      setMessage('Caso sincronizado con Mercado Pago. La resolución se actualiza con la respuesta verificada del proveedor.');
      await loadCases();
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  async function saveNote(event) {
    event.preventDefault();
    const reason = new FormData(event.currentTarget).get('reason').trim();
    setBusy(true);
    setError(null);
    setMessage('');
    try {
      setSelected(await api.addChargebackNote(selected.id, reason));
      setMessage('Nota administrativa registrada en la auditoría del pedido.');
      setNoteOpen(false);
    } catch (problem) { setError(problem); }
    finally { setBusy(false); }
  }

  const cases = result?.content || [];
  return <div className="container section admin-chargebacks">
    <PageTitle eyebrow="Administración" title="Contracargos">Revisá el estado y la documentación de los casos informados por Mercado Pago.</PageTitle>
    <ErrorMessage error={error} />
    <SuccessMessage>{message}</SuccessMessage>

    <div className="admin-chargeback-toolbar">
      <label className="field"><span>Resolución</span><select className="input" value={resolution} onChange={(event) => { setResolution(event.target.value); setPage(0); setSelected(null); }}><option value="">Todas</option><option value="OPEN">Abiertos</option><option value="WON">Resueltos a favor</option><option value="LOST">Resueltos en contra</option></select></label>
      <span className="muted">{result?.totalElements ?? 0} casos</span>
    </div>

    {loading ? <Loading>Cargando casos…</Loading> : cases.length ? <div className="admin-chargeback-layout">
      <section className="admin-chargeback-list" aria-label="Casos de contracargo">
        {cases.map((item) => <button className={`panel admin-chargeback-row ${selected?.id === item.id ? 'is-selected' : ''}`} key={item.id} onClick={() => openCase(item.id)} disabled={busy}>
          <div><strong>Caso #{item.id}</strong><span>{item.providerCaseId}</span></div>
          <div><strong>Pedido #{item.orderId}</strong><span>Pago #{item.paymentId}</span></div>
          <div><strong>{money(item.amount)} {item.currency}</strong><span>{item.grouped ? 'Agrupa varios pagos' : 'Pago individual'}</span></div>
          <div><span className={`admin-status ${item.resolution === 'WON' ? 'is-active' : ''}`}>{resolutionLabels[item.resolution] || item.resolution}</span><small>{item.documentationStatus || 'Documentación sin estado'}</small></div>
        </button>)}
        <Pagination page={page} totalPages={result.totalPages || 0} onChange={setPage} />
      </section>

      {selected ? <section className="panel admin-chargeback-detail">
        <div className="admin-panel-heading"><div><span className="eyebrow">Caso #{selected.id}</span><h2>{resolutionLabels[selected.resolution] || selected.resolution}</h2></div><button className="text-button" onClick={() => setSelected(null)}>Cerrar</button></div>
        <dl className="admin-chargeback-data"><div><dt>Identificador Mercado Pago</dt><dd>{selected.providerCaseId}</dd></div><div><dt>Pedido asociado</dt><dd><Link to={`/admin/pedidos/${selected.orderId}`}>Pedido #{selected.orderId}</Link></dd></div><div><dt>Pago asociado</dt><dd>#{selected.paymentId}</dd></div><div><dt>Importe</dt><dd>{money(selected.amount)} {selected.currency}</dd></div><div><dt>Documentación</dt><dd>{selected.documentationStatus || 'Sin estado informado'}</dd></div><div><dt>Fecha límite de documentación</dt><dd>{when(selected.documentationDeadline)}</dd></div><div><dt>Detección</dt><dd>{when(selected.detectedAt)}</dd></div><div><dt>Última verificación</dt><dd>{when(selected.verifiedAt)}</dd></div><div><dt>Actualización del proveedor</dt><dd>{when(selected.providerUpdatedAt)}</dd></div><div><dt>Cobertura</dt><dd>{selected.coverageApplied === null ? 'Pendiente' : selected.coverageApplied ? 'Aplicada' : 'No aplicada'}</dd></div><div><dt>Pagos agrupados</dt><dd>{selected.grouped ? 'Sí' : 'No'}</dd></div></dl>
        {selected.providerReason && <div className="admin-chargeback-provider-reason"><strong>Motivo informado por Mercado Pago</strong><p>{selected.providerReason}</p></div>}
        {selected.lastAdminNote && <div className="admin-chargeback-note"><strong>Última nota administrativa</strong><p>{selected.lastAdminNote}</p><small>{when(selected.lastNoteAt)} · operador #{selected.lastActorUserId ?? '—'}</small></div>}
        {canManage && <div className="admin-actions admin-chargeback-actions"><button className="button button-small" onClick={synchronize} disabled={busy}>Sincronizar con Mercado Pago</button><button className="button button-outline button-small" onClick={() => setNoteOpen(!noteOpen)} disabled={busy}>Agregar nota</button></div>}
        {!canManage && <p className="admin-inline-note">Tu rol puede consultar el caso. La sincronización y las notas administrativas requieren ADMIN.</p>}
        {noteOpen && <form className="admin-user-action-form" onSubmit={saveNote}><Field label="Nota administrativa (hasta 500 caracteres)" name="reason" required minLength={3} maxLength={500} autoFocus /><div className="admin-actions"><button className="button button-small" disabled={busy}>{busy ? 'Guardando…' : 'Guardar nota'}</button><button type="button" className="button button-outline button-small" onClick={() => setNoteOpen(false)}>Cancelar</button></div></form>}
      </section> : <aside className="panel admin-user-placeholder"><h2>Detalle del caso</h2><p className="muted">Seleccioná un caso para ver su estado y seguimiento administrativo.</p></aside>}
    </div> : <div className="panel admin-empty"><h2>No hay casos para mostrar</h2><p className="muted">Probá elegir otra resolución. Los casos se registran a partir de notificaciones o sincronizaciones verificadas de Mercado Pago.</p></div>}
  </div>;
}
