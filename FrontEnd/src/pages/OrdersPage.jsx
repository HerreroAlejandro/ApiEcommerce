import { useCallback, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { api } from '../lib/api';
import { ReplacementShipments } from '../components/ReplacementShipments';
import {
  dateTime,
  digitalDeliveryLabel,
  money,
  orderLabels,
  paymentLabels,
  safeCheckoutUrl,
  safeUrl,
} from '../lib/format';
import { useResource } from '../hooks/useResource';
import {
  EmptyState,
  ErrorMessage,
  Icon,
  Loading,
  PageTitle,
  Pagination,
  ResourceError,
  SuccessMessage,
} from '../components/ui';

function Status({ value, labels }) {
  return <span className={`badge status-${value?.toLowerCase()}`}>{labels[value] || value}</span>;
}

export function OrdersPage() {
  const [params, setParams] = useSearchParams();
  const requestedPage = Number(params.get('page') || 0);
  const page = Number.isInteger(requestedPage) && requestedPage >= 0 ? requestedPage : 0;
  const load = useCallback((signal) => api.orders(page, signal), [page]);
  const { data, loading, error, reload } = useResource(load);
  return (
    <div className="container section">
      <PageTitle
        eyebrow="Todo en un lugar"
        title="Mis pedidos"
        action={
          <Link className="text-button" to="/">
            Volver a la tienda <Icon name="arrow" size={16} />
          </Link>
        }
      >
        Consultá tus pagos, entregas y descargas.
      </PageTitle>
      {loading ? (
        <Loading />
      ) : error ? (
        <ResourceError error={error} retry={reload} />
      ) : !data?.content?.length ? (
        <EmptyState
          icon="box"
          title="Todavía no hay pedidos por acá"
          action={
            <Link className="button" to="/">
              Explorar productos
            </Link>
          }
        >
          Cuando hagas una compra, la vas a encontrar en esta sección.
        </EmptyState>
      ) : (
        <>
          <div className="orders-list">
            {data.content.map((order) => (
              <Link key={order.idOrder} className="order-card" to={`/pedidos/${order.idOrder}`}>
                <div className="order-card-icon">
                  <Icon name="box" size={24} />
                </div>
                <div>
                  <h2>Pedido #{order.idOrder}</h2>
                  <p>{dateTime(order.purchaseDateOrder)}</p>
                </div>
                <div className="order-statuses">
                  {order.paymentStatus !== 'REFUNDED' && <Status value={order.shipmentReturned ? 'SHIPMENT_RETURNED' : order.orderStatus} labels={{ ...orderLabels, SHIPMENT_RETURNED: 'Envío devuelto' }} />}
                  <Status value={order.paymentStatus} labels={paymentLabels} />
                </div>
                <strong>{money(order.totalOrder)}</strong>
                <Icon name="arrow" />
              </Link>
            ))}
          </div>
          <Pagination
            page={page}
            totalPages={data.totalPages}
            onChange={(value) => setParams({ page: value })}
          />
        </>
      )}
    </div>
  );
}

export function OrderPage() {
  const { id } = useParams();
  const load = useCallback(
    async (signal) => {
      const [order, deliveries, payments] = await Promise.all([
        api.order(id, signal),
        api.deliveries(id, signal),
        api.orderPayments(id, signal),
      ]);
      return { order, deliveries, payments };
    },
    [id],
  );
  const { data, loading, error, reload } = useResource(load);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState(null);
  const [message, setMessage] = useState('');
  const [canceling, setCanceling] = useState(false);
  async function pay() {
    setBusy(true);
    setProblem(null);
    try {
      const checkout = await api.checkout(id);
      const url = safeCheckoutUrl(checkout.checkoutUrl);
      if (!url) throw new Error('No se recibió un enlace de pago válido.');
      try {
        sessionStorage.setItem('ecommerce.checkoutOrder', String(id));
      } catch {
        /* Return page also links to the order list. */
      }
      window.location.assign(url);
    } catch (value) {
      setProblem(value);
      setBusy(false);
    }
  }
  async function cancel(event) {
    event.preventDefault();
    setBusy(true);
    setProblem(null);
    try {
      await api.cancelOrder(id, new FormData(event.currentTarget).get('reason').trim());
      setCanceling(false);
      reload();
    } catch (value) {
      setProblem(value);
    } finally {
      setBusy(false);
    }
  }
  async function download(delivery) {
    if (!window.confirm('La descarga tiene un solo intento. ¿Querés iniciarla ahora?')) return;
    setBusy(true);
    setProblem(null);
    setMessage('');
    try {
      const permission = await api.downloadToken(delivery.id);
      const result = await api.download(delivery.id, permission.token);
      const disposition = result.headers.get('Content-Disposition') || '';
      const encoded = disposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1];
      let filename =
        disposition.match(/filename="?([^";]+)"?/i)?.[1] || delivery.productName || 'descarga';
      if (encoded) {
        try {
          filename = decodeURIComponent(encoded);
        } catch {
          /* Keep the regular filename. */
        }
      }
      if (/\.bin$/i.test(filename)) {
        const signature = new Uint8Array(await result.blob.slice(0, 8).arrayBuffer());
        const rarHeader = [82, 97, 114, 33, 26, 7];
        const isRar = rarHeader.every((byte, index) => signature[index] === byte)
          && (signature[6] === 0 || (signature[6] === 1 && signature[7] === 0));
        if (isRar) filename = filename.replace(/\.bin$/i, '.rar');
      }
      const url = URL.createObjectURL(result.blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = filename.replace(/[\\/]/g, '_');
      document.body.append(anchor);
      anchor.click();
      anchor.remove();
      setTimeout(() => URL.revokeObjectURL(url), 30000);
      setMessage('El archivo se recibió. Revisá las descargas de tu navegador.');
    } catch (value) {
      setProblem(value);
    } finally {
      setBusy(false);
      reload();
    }
  }
  if (loading) return <Loading>Consultando tu pedido…</Loading>;
  if (error)
    return (
      <div className="container section">
        <ResourceError error={error} retry={reload} />
      </div>
    );
  const { order, deliveries, payments } = data;
  const digitalItems = order.itemsOrder.filter((item) => item.productType === 'DIGITAL');
  const mixed = order.deliveryMethod === 'SHIPPING' && digitalItems.length > 0;
  const physicalStatus = order.shipmentReturned ? 'SHIPMENT_RETURNED' : order.orderStatus;
  const physicalLabel = order.shipmentReturned ? 'Devuelto' : orderLabels[order.orderStatus];
  const digitalItemsWithoutAccess = digitalItems.filter((item) =>
    !deliveries.some((delivery) => delivery.orderItemId === item.idOrderItem));
  const canPay =
    order.orderStatus === 'PENDING' &&
    ['PENDING', 'FAILED'].includes(order.paymentStatus) &&
    (!order.expiresAt || new Date(order.expiresAt) > new Date());
  const address = order.shippingAddress;
  const tracking = order.shipmentTracking;
  return (
    <div className="container section">
      <Link className="text-button" to="/pedidos">
        ← Mis pedidos
      </Link>
      <PageTitle
        eyebrow={dateTime(order.purchaseDateOrder)}
        title={`Pedido #${order.idOrder}`}
        action={
          <button className="button button-outline" onClick={reload} disabled={busy}>
            Actualizar estado
          </button>
        }
      >
        {(mixed || order.paymentStatus !== 'REFUNDED') && (
          <Status value={physicalStatus} labels={mixed
            ? { [physicalStatus]: `Envío físico · ${physicalLabel}` }
            : { ...orderLabels, SHIPMENT_RETURNED: 'Envío devuelto' }} />
        )}{' '}
        <Status value={order.paymentStatus} labels={paymentLabels} />
      </PageTitle>
      <ErrorMessage error={problem} />
      <SuccessMessage>{message}</SuccessMessage>
      <div className="two-column">
        <div className="stack">
          <section className="panel">
            <h2>Lo que elegiste</h2>
            {order.itemsOrder.map((item) => (
              <div className="order-line" key={item.idOrderItem}>
                <div>
                  <h3>{item.productName}</h3>
                  <p>
                    {item.amountOrderItem} × {money(item.priceOrderItem)}
                  </p>
                  {item.canceledQuantity > 0 && (
                    <small>{item.canceledQuantity} unidades excluidas de la entrega.</small>
                  )}
                  {item.refundedQuantity > 0 && (
                    <small> · {item.refundedQuantity} unidades reembolsadas.</small>
                  )}
                </div>
                <strong>{money(item.subtotal)}</strong>
              </div>
            ))}
          </section>
          {address && (
            <section className="panel">
              <h2>
                <Icon name="box" /> Entrega
              </h2>
              <address>
                <strong>{address.recipientName}</strong>
                <br />
                {address.street} {address.streetNumber}
                {address.apartment && `, ${address.apartment}`}
                <br />
                {address.city}, {address.region} · {address.postalCode}
                <br />
                {address.countryCode} · {address.phone}
              </address>
              {tracking ? (
                <div className="tracking">
                  <h3>{tracking.carrier}</h3>
                  <p>Seguimiento: {tracking.trackingNumber}</p>
                  {tracking.shippedAt && <p>Despachado: {dateTime(tracking.shippedAt)}</p>}
                  {tracking.deliveredAt && <p>Entregado: {dateTime(tracking.deliveredAt)}</p>}
                  {safeUrl(tracking.trackingUrl) && (
                    <a
                      className="text-button"
                      href={safeUrl(tracking.trackingUrl)}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      Seguir envío ↗
                    </a>
                  )}
                </div>
              ) : (
                <p className="muted">El seguimiento aparecerá cuando se prepare el envío.</p>
              )}
            </section>
          )}
          {order.deliveryMethod === 'SHIPPING' && ['SHIPPED', 'DELIVERED'].includes(order.orderStatus) && (
            <ReplacementShipments key={order.idOrder} order={order} />
          )}
          {(deliveries.length > 0 || digitalItemsWithoutAccess.length > 0) && (
            <section className="panel">
              <h2>
                <Icon name="download" /> Tus descargas
              </h2>
              {deliveries.length > 0 && <p className="muted">
                Cada producto admite dos descargas durante los siete días posteriores a su
                habilitación. Si necesitás otro intento, contactá al comercio.
              </p>}
              {digitalItemsWithoutAccess.map((item) => (
                <div className="delivery-row" key={`item-${item.idOrderItem}`}>
                  <div>
                    <h3>{item.productName}</h3>
                    <small>{digitalDeliveryLabel(null, order, item)}</small>
                  </div>
                </div>
              ))}
              {deliveries.map((delivery) => (
                <div className="delivery-row" key={delivery.id}>
                  <div>
                    <h3>{delivery.productName}</h3>
                    <small>
                      {digitalDeliveryLabel(delivery, order)}
                    </small>
                    {delivery.status !== 'REVOKED' && delivery.accessExpiresAt && (
                      <small> · Hasta {new Date(delivery.accessExpiresAt).toLocaleString('es-AR')}</small>
                    )}
                  </div>
                  <button
                    className="button button-outline button-small"
                    disabled={
                      busy ||
                      delivery.expired ||
                      delivery.status !== 'AVAILABLE' ||
                      !['PAID', 'PARTIALLY_REFUNDED'].includes(order.paymentStatus)
                    }
                    onClick={() => download(delivery)}
                  >
                    <Icon name="download" size={16} />
                    Descargar
                  </button>
                </div>
              ))}
            </section>
          )}
          {payments.length > 0 && (
            <section className="panel customer-payment-attempts">
              <h2>Intentos de pago</h2>
              <p className="muted">Consultá los pagos registrados para este pedido.</p>
              {payments.map((payment) => (
                <article className="customer-payment-attempt" key={payment.id}>
                  <div><strong>Pago #{payment.id}</strong><span>{payment.paymentMethod || payment.paymentType || 'Medio no informado'}</span></div>
                  <div><strong>{money(payment.amount)}</strong><span>{payment.providerStatus || 'Estado no informado'}</span></div>
                  {payment.refundedAmount > 0 && <span className="muted">Reembolsado: {money(payment.refundedAmount)}</span>}
                  {payment.reviewReason && payment.reviewReason !== 'NONE' && <small>En revisión: {payment.reviewReason}</small>}
                  <small>Actualizado: {dateTime(payment.approvedAt || payment.verifiedAt)}</small>
                </article>
              ))}
            </section>
          )}
        </div>
        <aside className="summary">
          <h2>Resumen</h2>
          <div className="summary-row">
            <span>Productos</span>
            <strong>{money(order.itemsSubtotal)}</strong>
          </div>
          <div className="summary-row">
            <span>Envío</span>
            <strong>{money(order.shippingCost)}</strong>
          </div>
          <div className="summary-total">
            <span>Total original</span>
            <strong>{money(order.totalOrder)}</strong>
          </div>
          {order.paymentStatus === 'PARTIALLY_REFUNDED' && (
            <p className="muted">
              El total corresponde a la compra original. Las unidades reembolsadas se indican en el
              detalle.
            </p>
          )}
          {canPay && (
            <>
              <p className="summary-note">
                <Icon name="clock" size={16} />
                Pago disponible hasta {dateTime(order.expiresAt)}.
              </p>
              <button className="button button-full" disabled={busy} onClick={pay}>
                {busy ? 'Procesando…' : 'Pagar con Mercado Pago'}
                <Icon name="arrow" />
              </button>
              <button
                className="text-button danger"
                disabled={busy}
                onClick={() => setCanceling((value) => !value)}
              >
                Cancelar pedido
              </button>
            </>
          )}
          {order.paymentStatus === 'REVIEW' && (
            <p className="notice">
              El pago está en revisión. Por el momento no se puede cancelar ni continuar el pago de
              este pedido.
            </p>
          )}
          {canceling && (
            <form onSubmit={cancel} className="form-stack">
              <label className="field">
                <span>Motivo de cancelación</span>
                <textarea className="input" name="reason" required maxLength={500} rows={3} />
              </label>
              <button className="button button-outline" disabled={busy}>
                Confirmar cancelación
              </button>
            </form>
          )}
        </aside>
      </div>
    </div>
  );
}

export function PaymentReturnPage() {
  const [id] = useState(() => {
    try {
      return sessionStorage.getItem('ecommerce.checkoutOrder');
    } catch {
      return null;
    }
  });
  const load = useCallback((signal) => (id ? api.order(id, signal) : Promise.resolve(null)), [id]);
  const { data, loading, error, reload } = useResource(load);
  return (
    <div className="container section">
      <div className="return-panel">
        <div className="empty-icon">
          <Icon name="lock" size={30} />
        </div>
        <span className="eyebrow">De vuelta en la tienda</span>
        <h1>Consultemos tu pago.</h1>
        <p>
          El resultado se confirma con la información del pedido, no con la pantalla de retorno.
        </p>
        {loading ? (
          <Loading />
        ) : error ? (
          <ResourceError error={error} retry={reload} />
        ) : data ? (
          <>
            <Status value={data.paymentStatus} labels={paymentLabels} />
            <p>
              Pedido #{data.idOrder} · {money(data.totalOrder)}
            </p>
            {['PENDING', 'FAILED'].includes(data.paymentStatus) && (
              <p>
                La confirmación puede demorar unos momentos. Actualizá el estado antes de intentar
                pagar nuevamente.
              </p>
            )}
            <div className="button-row">
              <button className="button button-outline" onClick={reload}>
                Consultar nuevamente
              </button>
              <Link className="button" to={`/pedidos/${data.idOrder}`}>
                Ver pedido <Icon name="arrow" />
              </Link>
            </div>
          </>
        ) : (
          <Link className="button" to="/pedidos">
            Consultar mis pedidos
          </Link>
        )}
      </div>
    </div>
  );
}
