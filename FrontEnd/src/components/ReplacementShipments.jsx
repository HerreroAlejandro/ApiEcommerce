import { useEffect, useRef, useState } from 'react';
import { api } from '../lib/api';
import { dateTime, safeUrl } from '../lib/format';
import { ErrorMessage, Field } from './ui';

const labels = {
  PREPARING: 'Reemplazo en preparación',
  SHIPPED: 'Reemplazo en camino',
  DELIVERED: 'Reemplazo entregado',
  CANCELED: 'Reemplazo cancelado',
};

export function ReplacementShipments({ order, admin = false, canManage = false, receipt }) {
  const [shipments, setShipments] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [selectedItem, setSelectedItem] = useState('');
  const reference = useRef(null);
  const id = order.idOrder;

  useEffect(() => {
    const abort = new AbortController();
    api.replacementShipments(id, admin, abort.signal)
      .then(setShipments)
      .catch((failure) => {
        if (!abort.signal.aborted) setError(failure);
      });
    return () => abort.abort();
  }, [id, admin]);

  const paid = ['PAID', 'PARTIALLY_REFUNDED'].includes(order.paymentStatus);
  const received = receipt?.status === 'RECEIVED' ? receipt.items ?? [] : [];
  const choices = received.map((line) => {
    const item = order.itemsOrder?.find((candidate) => candidate.idOrderItem === line.orderItemId);
    const replaced = (shipments ?? []).filter((shipment) => shipment.orderItemId === line.orderItemId
      && shipment.status !== 'CANCELED').reduce((total, shipment) => total + shipment.quantity, 0);
    const refunded = Math.max(0, (item?.refundRequestedQuantity ?? 0) - (item?.canceledQuantity ?? 0));
    return { ...line, productName: item?.productName, available: line.receivedQuantity - replaced - refunded };
  }).filter((line) => line.available > 0);
  const selected = choices.find((line) => String(line.orderItemId) === selectedItem);
  const showForm = canManage && paid && choices.length > 0 && shipments !== null;

  async function save(action) {
    setBusy(true);
    setError(null);
    try {
      const next = await action();
      setShipments((current) => [next, ...(current ?? []).filter((item) => item.id !== next.id)]
        .sort((a, b) => b.id - a.id));
      return true;
    } catch (failure) {
      setError(failure);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function create(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = Object.fromEntries(new FormData(form));
    const body = { ...fields, orderItemId: Number(fields.orderItemId), quantity: Number(fields.quantity) };
    const signature = JSON.stringify(body);
    if (reference.current?.signature !== signature) {
      reference.current = { signature, value: crypto.randomUUID() };
    }
    if (await save(() => api.createReplacementShipment(id, { ...body, reference: reference.current.value }))) {
      reference.current = null;
      setSelectedItem('');
      form.reset();
    }
  }

  if (!showForm && !shipments?.length && !error) return null;
  return (
    <section className="panel stack">
      <h2>Envíos de reemplazo</h2>
      {error && <ErrorMessage error={error} />}
      {shipments?.map((shipment) => (
        <article key={shipment.id} className="stack">
          <strong>{labels[shipment.status]}</strong>
          <span>{shipment.productName} · {shipment.quantity} unidad(es)</span>
          <span>{shipment.carrier} · {shipment.trackingNumber}</span>
          {shipment.shippedAt && <small>Despachado {dateTime(shipment.shippedAt)}</small>}
          {shipment.deliveredAt && <small>Entregado {dateTime(shipment.deliveredAt)}</small>}
          {safeUrl(shipment.trackingUrl) && <a href={safeUrl(shipment.trackingUrl)} target="_blank" rel="noreferrer">Seguir reemplazo</a>}
          {canManage && shipment.status === 'PREPARING' && (
            <div className="button-row">
              {paid && <button className="button button-small" disabled={busy} onClick={() => save(() => api.updateReplacementShipment(id, shipment.id, 'SHIPPED'))}>Marcar en camino</button>}
              <button className="button button-outline button-small" disabled={busy} onClick={() => save(() => api.updateReplacementShipment(id, shipment.id, 'CANCELED'))}>Cancelar reemplazo</button>
            </div>
          )}
          {canManage && shipment.status === 'SHIPPED' && (
            <button className="button button-small" disabled={busy} onClick={() => save(() => api.updateReplacementShipment(id, shipment.id, 'DELIVERED'))}>Marcar entregado</button>
          )}
        </article>
      ))}
      {showForm && (
        <form className="stack" onSubmit={create}>
          <h3>Registrar reemplazo</h3>
          <Field label="Artículo recibido">
            <select name="orderItemId" value={selected ? selectedItem : ''} onChange={(event) => setSelectedItem(event.target.value)} required>
              <option value="" disabled>Seleccioná un artículo</option>
              {choices.map((line) => (
                <option key={line.orderItemId} value={line.orderItemId}>
                  {line.productName ?? `Artículo #${line.orderItemId}`} ({line.available})
                </option>
              ))}
            </select>
          </Field>
          <Field label="Cantidad"><input name="quantity" type="number" min="1" max={selected?.available} defaultValue="1" required /></Field>
          <Field label="Transportista"><input name="carrier" maxLength="60" required /></Field>
          <Field label="Número de seguimiento"><input name="trackingNumber" maxLength="80" required /></Field>
          <Field label="URL de seguimiento"><input name="trackingUrl" type="url" maxLength="200" /></Field>
          <Field label="Motivo del reemplazo"><textarea name="reason" maxLength="500" required /></Field>
          <button className="button button-small" disabled={busy || !selected}>Registrar reemplazo</button>
        </form>
      )}
    </section>
  );
}
