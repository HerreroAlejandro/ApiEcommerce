export class ApiError extends Error {
  constructor(message, { status = 0, code, errors = {} } = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.errors = errors;
  }
}

export function createHttpClient({
  baseUrl,
  getToken = () => null,
  onUnauthorized = () => {},
  fetcher = fetch,
}) {
  const base = baseUrl.replace(/\/$/, '');

  return async function request(
    path,
    { method = 'GET', body, signal, auth = true, headers = {}, responseType } = {},
  ) {
    if (!path.startsWith('/') || path.startsWith('//'))
      throw new Error('La ruta debe pertenecer a la API');
    const controller = new AbortController();
    const cancel = () => controller.abort();
    if (signal?.aborted) cancel();
    signal?.addEventListener('abort', cancel, { once: true });
    const timeout = setTimeout(cancel, 20000);
    const token = auth ? getToken() : null;
    try {
      const response = await fetcher(`${base}${path}`, {
        method,
        signal: controller.signal,
        cache: 'no-store',
        credentials: 'omit',
        headers: {
          Accept: 'application/json, application/problem+json, text/plain',
          ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
          ...headers,
          ...(token ? { Authorization: `Bearer ${token}` } : {}),
        },
        ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
      });
      if (response.status === 401 && token) onUnauthorized(token);
      if (response.ok && responseType === 'blob')
        return { blob: await response.blob(), headers: response.headers };
      const text = response.status === 204 ? '' : await response.text();
      let data = text;
      const contentType = response.headers.get('content-type') || '';
      const expectsRawText = response.ok && responseType === 'text';
      if (text && !expectsRawText && contentType.includes('json')) {
        try {
          data = JSON.parse(text);
        } catch {
          throw new ApiError('La API devolvió una respuesta que no se pudo leer.');
        }
      }
      if (!response.ok) {
        const unauthorizedMessage = token
          ? 'Tu sesión venció. Volvé a ingresar.'
          : path === '/users/login'
            ? 'El correo o la contraseña no son correctos.'
            : 'Iniciá sesión para realizar esta operación.';
        const message =
          response.status === 401 && path === '/users/login'
            ? unauthorizedMessage
            : data?.detail ||
              (response.status === 401
                ? unauthorizedMessage
                : 'No pudimos completar la operación.');
        throw new ApiError(
          message,
          {
            status: response.status,
            code: data?.code,
            errors: data?.errors,
          },
        );
      }
      return text ? data : null;
    } catch (error) {
      if (signal?.aborted) throw new DOMException('Solicitud cancelada', 'AbortError');
      if (error instanceof ApiError) throw error;
      throw new ApiError(
        controller.signal.aborted
          ? 'La solicitud tardó demasiado. Consultá el estado antes de repetir la operación.'
          : 'No pudimos conectar con la tienda. Intentá nuevamente en unos momentos.',
      );
    } finally {
      clearTimeout(timeout);
      signal?.removeEventListener('abort', cancel);
    }
  };
}
