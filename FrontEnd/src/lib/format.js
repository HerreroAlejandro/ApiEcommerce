export const money = (value) =>
  new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS' }).format(Number(value || 0));
export const dateTime = (value) =>
  value
    ? new Intl.DateTimeFormat('es-AR', { dateStyle: 'medium', timeStyle: 'short' }).format(
        new Date(value),
      )
    : '—';
export function safeUrl(value) {
  try {
    const url = new URL(value);
    return ['http:', 'https:'].includes(url.protocol) ? url.href : null;
  } catch {
    return null;
  }
}
export function safeCheckoutUrl(value) {
  const safe = safeUrl(value);
  if (!safe) return null;
  const url = new URL(safe);
  return url.protocol === 'https:' &&
    !url.username &&
    !url.password &&
    (url.hostname === 'mercadopago.com.ar' || url.hostname.endsWith('.mercadopago.com.ar'))
    ? safe
    : null;
}
export const orderLabels = {
  PENDING: 'Pendiente',
  CONFIRMED: 'Confirmado',
  SHIPPED: 'En camino',
  DELIVERED: 'Entregado',
  CANCELED: 'Cancelado',
  EXPIRED: 'Vencido',
};
export const paymentLabels = {
  PENDING: 'Pago pendiente',
  PAID: 'Pagado',
  FAILED: 'Pago rechazado',
  REVIEW: 'En revisión',
  REFUNDED: 'Reembolsado',
  PARTIALLY_REFUNDED: 'Reembolso parcial',
  CHARGED_BACK: 'Contracargo',
};
