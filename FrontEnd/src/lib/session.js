const key = 'ecommerce.session';
let token = null;
try {
  token = sessionStorage.getItem(key);
} catch {
  /* Session can still run in memory. */
}
const listeners = new Set();

export function getToken() {
  return token;
}
export function setToken(value) {
  token = value;
  try {
    if (value) sessionStorage.setItem(key, value);
    else sessionStorage.removeItem(key);
  } catch {
    /* Storage may be unavailable in private browser settings. */
  }
}
export function invalidateSession(requestToken) {
  if (requestToken !== token) return;
  setToken(null);
  listeners.forEach((listener) => listener());
}
export function onSessionExpired(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}
export function expiresAt(value) {
  try {
    const part = value.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const payload = JSON.parse(atob(part));
    return Number.isFinite(payload.exp) ? payload.exp * 1000 : 0;
  } catch {
    return 0;
  }
}
