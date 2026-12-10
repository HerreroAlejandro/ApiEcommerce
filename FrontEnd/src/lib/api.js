import { createHttpClient } from './http';
import { getToken, invalidateSession } from './session';

export const request = createHttpClient({
  baseUrl: import.meta.env.VITE_API_URL || (import.meta.env.DEV ? '/api' : 'http://localhost:8080'),
  getToken,
  onUnauthorized: invalidateSession,
});

function query(values) {
  const params = new URLSearchParams();
  Object.entries(values).forEach(([key, value]) => {
    if (value !== '' && value !== undefined && value !== null) params.set(key, value);
  });
  return params.toString();
}

export const api = {
  categories: (signal) => request('/categories', { auth: false, signal }),
  adminCategories: (signal) => request('/admin/categories', { signal }),
  createCategory: (name) => request('/admin/categories', { method: 'POST', body: { name } }),
  setCategoryActive: (id, active) =>
    request(`/admin/categories/${encodeURIComponent(id)}/active`, { method: 'PATCH', body: { active } }),
  products: (filters, signal) =>
    request(`/products/ShowProducts?${query(filters)}`, { auth: false, signal }),
  product: (id, signal) =>
    request(`/products/GetProductById/${encodeURIComponent(id)}`, { auth: false, signal }),
  adminProducts: (filters = {}, signal) =>
    request(`/admin/products/AdminShowProducts?${query(filters)}`, { signal }),
  adminProduct: (id, signal) =>
    request(`/admin/products/AdminGetProductById/${encodeURIComponent(id)}`, { signal }),
  createProduct: (body) =>
    request('/admin/products/SaveProduct', {
      method: 'POST',
      body,
      responseType: 'text',
    }),
  updateProduct: (id, body) =>
    request(`/admin/products/UpdateInfo/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body,
      responseType: 'text',
    }),
  updateProductPrice: (id, newPriceProduct) =>
    request(`/admin/products/UpdatePrice/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: { newPriceProduct },
      responseType: 'text',
    }),
  adjustProductPrice: (id, percentage) =>
    request(`/admin/products/AdjustPrice/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: { percentage },
      responseType: 'text',
    }),
  updateProductStock: (id, newStockProduct) =>
    request(`/admin/products/UpdateStock/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: { newStockProduct },
      responseType: 'text',
    }),
  adjustProductStock: (id, adjustment) =>
    request(`/admin/products/AdjustStock/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: { adjustment },
      responseType: 'text',
    }),
  setProductActive: (id, active) =>
    request(`/admin/products/${active ? 'Enable' : 'Disable'}/${encodeURIComponent(id)}`, {
      method: 'PUT',
      responseType: 'text',
    }),
  deleteProduct: (id) =>
    request(`/admin/products/DeleteProduct/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  adminUsers: ({ page = 0, size = 10, role = '', sort = 'id,asc' } = {}, signal) =>
    request(`/admin/ShowAll?${query({ page, size, role, sort })}`, { signal }),
  adminUser: (id, signal) =>
    request(`/admin/getUserById/${encodeURIComponent(id)}`, { signal }),
  adminUserByEmail: (email, signal) =>
    request(`/admin/getUserByEmail/${encodeURIComponent(email)}`, { signal }),
  adminUsersByName: (firstName, lastName, signal) =>
    request(`/admin/getUserByName?${query({ firstName, lastName })}`, { signal }),
  adminUserStatusHistory: (id, page = 0, size = 10, signal) =>
    request(`/admin/users/${encodeURIComponent(id)}/status-history?${query({ page, size })}`, { signal }),
  adminUserRoleHistory: (id, page = 0, size = 10, signal) =>
    request(`/admin/users/${encodeURIComponent(id)}/role-history?${query({ page, size })}`, { signal }),
  updateAdminUserRoles: (id, roles, reason) =>
    request(`/admin/users/${encodeURIComponent(id)}/roles`, {
      method: 'PUT',
      body: { roles, reason },
    }),
  changeAdminUserStatus: (id, action, reason) =>
    request(`/admin/users/${encodeURIComponent(id)}/${action}`, { method: 'PATCH', body: { reason } }),
  resetAdminUserPassword: (id, newPassword, confirmPassword) =>
    request(`/admin/${encodeURIComponent(id)}/password`, {
      method: 'PATCH',
      body: { newPassword, confirmPassword },
    }),
  adminOrders: (filters = {}, signal) =>
    request(`/admin/orders/getOrders?${query(filters)}`, { signal }),
  adminOrderActionQueue: (page = 0, size = 20, signal) =>
    request(`/admin/orders/action-queue?${query({ page, size })}`, { signal }),
  adminOrder: (id, signal) =>
    request(`/admin/orders/${encodeURIComponent(id)}`, { signal }),
  adminOrderHistory: (id, page = 0, size = 20, signal) =>
    request(`/admin/orders/${encodeURIComponent(id)}/history?${query({ page, size })}`, { signal }),
  updateAdminOrderStatus: (id, status, reason) =>
    request(`/admin/orders/${encodeURIComponent(id)}/status`, {
      method: 'PATCH',
      body: { status, reason },
    }),
  cancelAdminOrder: (id, reason) =>
    request(`/admin/orders/${encodeURIComponent(id)}/cancel`, {
      method: 'PATCH',
      body: { reason },
    }),
  updateAdminShipment: (id, body) =>
    request(`/admin/orders/${encodeURIComponent(id)}/shipment`, { method: 'PATCH', body }),
  adminPayments: (orderId, signal) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/payments`, { signal }),
  orderPayments: (orderId, signal) =>
    request(`/orders/${encodeURIComponent(orderId)}/payments`, { signal }),
  adminReviewPayments: (page = 0, size = 20, signal) =>
    request(`/admin/payments/review?${query({ page, size })}`, { signal }),
  adminPaymentRefundHistory: (paymentId, signal) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/refund/history`, { signal }),
  adminRefundAttemptsForRefund: (paymentId, refundId, page = 0, size = 20, signal) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/refund/${encodeURIComponent(refundId)}/attempts?${query({ page, size })}`, { signal }),
  refundPayment: (paymentId, reason) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/refund`, { method: 'POST', body: { reason } }),
  refundPaymentItems: (paymentId, body) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/refund/items`, { method: 'POST', body }),
  retryPaymentRefund: (paymentId, previousAttemptId, reason) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/refund/retry`, {
      method: 'POST',
      body: { previousAttemptId, reason },
    }),
  continueLatePayment: (paymentId, reason) =>
    request(`/admin/payments/${encodeURIComponent(paymentId)}/late-approval/continue`, {
      method: 'POST',
      body: { reason },
    }),
  synchronizePaymentOrder: (providerOrderId) =>
    request(`/admin/payment-checkouts/${encodeURIComponent(providerOrderId)}/sync`, { method: 'POST' }),
  verifyOrderPayment: (orderId) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/payments/sync`, { method: 'POST' }),
  adminChargebacks: (resolution = '', page = 0, size = 20, signal) =>
    request(`/admin/chargebacks?${query({ resolution, page, size })}`, { signal }),
  adminChargeback: (id, signal) =>
    request(`/admin/chargebacks/${encodeURIComponent(id)}`, { signal }),
  synchronizeChargeback: (id) =>
    request(`/admin/chargebacks/${encodeURIComponent(id)}/sync`, { method: 'POST' }),
  addChargebackNote: (id, reason) =>
    request(`/admin/chargebacks/${encodeURIComponent(id)}/notes`, { method: 'POST', body: { reason } }),
  replacementShipments: (id, admin, signal) =>
    request(`${admin ? '/admin' : ''}/orders/${encodeURIComponent(id)}/replacement-shipments`, { signal }),
  createReplacementShipment: (id, body) =>
    request(`/admin/orders/${encodeURIComponent(id)}/replacement-shipments`, { method: 'POST', body }),
  updateReplacementShipment: (id, shipmentId, status) =>
    request(`/admin/orders/${encodeURIComponent(id)}/replacement-shipments/${shipmentId}/${status}`, { method: 'PATCH' }),
  adminPhysicalReturns: (status = '', page = 0, size = 20, signal) =>
    request(`/admin/physical-returns?${query({ status, page, size })}`, { signal }),
  adminPhysicalReturn: (orderId, signal) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/physical-return`, { signal }),
  requestPhysicalReturn: (orderId, reason) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/physical-return`, { method: 'POST', body: { reason } }),
  receivePhysicalReturn: (orderId, body) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/physical-return/receive`, { method: 'POST', body }),
  waivePhysicalReturn: (orderId, reason) =>
    request(`/admin/orders/${encodeURIComponent(orderId)}/physical-return/waive`, { method: 'POST', body: { reason } }),
  adminDigitalDeliveries: (orderId, signal) =>
    request(`/admin/digital-deliveries/order/${encodeURIComponent(orderId)}`, { signal }),
  reopenDigitalDelivery: (deliveryId, reason) =>
    request(`/admin/digital-deliveries/${encodeURIComponent(deliveryId)}/reopen`, { method: 'POST', body: { reason } }),
  confirmDigitalDelivery: (deliveryId, reason) =>
    request(`/admin/digital-deliveries/${encodeURIComponent(deliveryId)}/confirm`, { method: 'POST', body: { reason } }),
  adminCarts: (filters = {}, signal) =>
    request(`/admin/cart/getCarts?${query(filters)}`, { signal }),
  adminCart: (id, signal) =>
    request(`/admin/cart/getCartById/${encodeURIComponent(id)}`, { signal }),
  adminCartByUserId: (userId, signal) =>
    request(`/admin/cart/getCartByUserId/${encodeURIComponent(userId)}`, { signal }),
  adminCartByUserEmail: (email, signal) =>
    request(`/admin/cart/getCartByUserEmail/${encodeURIComponent(email)}`, { signal }),
  adminCartsByDateRange: (start, end, signal) =>
    request(`/admin/cart/getCartsByDateRange?${query({ start, end })}`, { signal }),
  adminCartHistory: (cartId, page = 0, size = 20, signal) =>
    request(`/admin/cart/${encodeURIComponent(cartId)}/history?${query({ page, size })}`, { signal }),
  setAdminCartActive: (cartId, active, reason) =>
    request(`/admin/cart/${encodeURIComponent(cartId)}/${active ? 'enable' : 'disable'}`, { method: 'PATCH', body: { reason } }),
  deleteAdminCart: (cartId, reason) =>
    request(`/admin/cart/deleteCartById/${encodeURIComponent(cartId)}`, { method: 'DELETE', body: { reason } }),
  clearAdminCart: (cartId, reason) =>
    request(`/admin/cart-items/cart/${encodeURIComponent(cartId)}/clear`, { method: 'DELETE', body: { reason } }),
  addAdminCartItem: (body) => request('/admin/cart-items/addItem', { method: 'POST', body }),
  updateAdminCartItemAmount: (itemId, amount, reason) =>
    request(`/admin/cart-items/${encodeURIComponent(itemId)}/amount`, { method: 'PUT', body: { amount, reason } }),
  adjustAdminCartItemAmount: (itemId, action, amount, reason) =>
    request(`/admin/cart-items/${encodeURIComponent(itemId)}/${action}`, { method: 'PATCH', body: { amount, reason } }),
  removeAdminCartItem: (itemId, reason) =>
    request(`/admin/cart-items/${encodeURIComponent(itemId)}`, { method: 'DELETE', body: { reason } }),
  createStoreSale: (body) => request('/admin/store-sales', { method: 'POST', body }),
  refundStoreSale: (orderId, reason) =>
    request(`/admin/store-sales/${encodeURIComponent(orderId)}/refund`, { method: 'POST', body: { reason } }),
  resetMyPassword: (body) => request('/users/changePassword', { responseType: 'text', method: 'PATCH', body }),
  deactivateMyAccount: () => request('/users/deactivate', { responseType: 'text', method: 'PATCH' }),
  requestAccountRecovery: (email) =>
    request('/users/account-recovery', { responseType: 'text', method: 'POST', body: { email }, auth: false }),
  activateAccountRecovery: (token) =>
    request(`/users/account-recovery/activate?${query({ token })}`, { responseType: 'text', method: 'PATCH', auth: false }),
  login: (body) => request('/users/login', { method: 'POST', body, auth: false, responseType: 'text' }),
  register: (body) => request('/users/register', { responseType: 'text', method: 'POST', body, auth: false }),
  verifyEmail: (token) =>
    request('/users/email-verification/confirm', { responseType: 'text', method: 'POST', body: { token }, auth: false }),
  resendVerification: (email) =>
    request('/users/email-verification/resend', { responseType: 'text', method: 'POST', body: { email }, auth: false }),
  recoverPassword: (email) =>
    request('/users/password-recovery', { responseType: 'text', method: 'POST', body: { email }, auth: false }),
  resetPassword: (token, body) =>
    request(`/users/password-recovery/reset?${query({ token })}`, {
      responseType: 'text',
      method: 'PATCH',
      body,
      auth: false,
    }),
  profile: (signal) => request('/users/profile', { signal }),
  updateProfile: (body) => request('/users/updateMyProfile', { method: 'PATCH', body }),
  cart: (signal) => request('/cart/getMyCart', { signal }),
  addItem: (productId, amount = 1) =>
    request(`/cartItem/addItemToCart?${query({ productId, amount })}`, { method: 'POST' }),
  updateItem: (id, newAmount) =>
    request(`/cartItem/${id}/amount?${query({ newAmount })}`, { method: 'PUT' }),
  removeItem: (cartItemId) =>
    request(`/cartItem/removeItemFromCart?${query({ cartItemId })}`, { method: 'DELETE' }),
  clearCart: () => request('/cart/clear', { method: 'DELETE' }),
  shippingRate: (signal) => request('/orders/shipping-rate', { signal }),
  createOrder: (body) => request('/orders/createOrder', { method: 'POST', body }),
  orders: (page, signal) => request(`/orders/getMyOrders?${query({ page, size: 10 })}`, { signal }),
  order: (id, signal) => request(`/orders/${encodeURIComponent(id)}`, { signal }),
  checkout: (id) => request(`/orders/${id}/checkout`, { method: 'POST' }),
  cancelOrder: (id, reason) =>
    request(`/orders/${id}/cancel`, { method: 'PATCH', body: { reason } }),
  deliveries: (id, signal) => request(`/orders/${id}/digital-deliveries`, { signal }),
  downloadToken: (id) => request(`/digital-deliveries/${id}/download-token`, { method: 'POST' }),
  download: (id, token) =>
    request(`/digital-deliveries/${id}/download`, {
      headers: { 'X-Download-Token': token },
      responseType: 'blob',
    }),
};
