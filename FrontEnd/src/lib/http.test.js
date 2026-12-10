import test from 'node:test';
import assert from 'node:assert/strict';
import { ApiError, createHttpClient } from './http.js';
import { safeCheckoutUrl, safeUrl } from './format.js';

test('login remains anonymous and accepts a raw text JWT', async () => {
  let sent;
  const request = createHttpClient({
    baseUrl: 'http://localhost:8080/',
    getToken: () => 'old-token',
    fetcher: async (url, options) => {
      sent = { url, options };
      return new Response('new-token', { headers: { 'Content-Type': 'text/plain' } });
    },
  });
  assert.equal(
    await request('/users/login', {
      method: 'POST',
      body: { email: 'test@example.com', password: 'password' },
      auth: false,
    }),
    'new-token',
  );
  assert.equal(sent.url, 'http://localhost:8080/users/login');
  assert.equal(sent.options.headers.Authorization, undefined);
  assert.equal(sent.options.credentials, 'omit');
});

test('login accepts the JWT as raw text even if the server labels it as JSON', async () => {
  const request = createHttpClient({
    baseUrl: 'http://localhost:8080',
    fetcher: async () => new Response('new-token', { headers: { 'Content-Type': 'application/json' } }),
  });
  assert.equal(
    await request('/users/login', { method: 'POST', body: {}, auth: false, responseType: 'text' }),
    'new-token',
  );
});

test('registration accepts a plain-text confirmation labelled as JSON', async () => {
  const message = 'Cuenta pendiente de verificacion.';
  const request = createHttpClient({
    baseUrl: '',
    fetcher: async () =>
      new Response(message, { status: 201, headers: { 'Content-Type': 'application/json' } }),
  });
  assert.equal(
    await request('/users/register', { method: 'POST', auth: false, responseType: 'text' }),
    message,
  );
});

test('validation errors preserve HTTP code and field messages without retrying mutations', async () => {
  let calls = 0;
  const request = createHttpClient({
    baseUrl: '',
    fetcher: async () => {
      calls += 1;
      return Response.json(
        {
          detail: 'Revisá la solicitud',
          code: 'INVALID_REQUEST',
          errors: { email: 'Correo inválido' },
        },
        { status: 400 },
      );
    },
  });
  await assert.rejects(request('/users/register', { method: 'POST', body: {}, auth: false, responseType: 'text' }), (error) => {
    assert.ok(error instanceof ApiError);
    assert.equal(error.status, 400);
    assert.equal(error.errors.email, 'Correo inválido');
    return true;
  });
  assert.equal(calls, 1);
});

test('a 401 reports the token from that request; public failures do not invalidate sessions', async () => {
  const invalidated = [];
  const request = createHttpClient({
    baseUrl: '',
    getToken: () => 'session-a',
    onUnauthorized: (token) => invalidated.push(token),
    fetcher: async () => Response.json({ detail: 'Sesión vencida' }, { status: 401 }),
  });
  await assert.rejects(request('/users/profile'));
  await assert.rejects(request('/users/login', { method: 'POST', auth: false }));
  assert.deepEqual(invalidated, ['session-a']);
});

test('204 mutations and download blobs are handled without JSON assumptions', async () => {
  const empty = createHttpClient({
    baseUrl: '',
    fetcher: async () => new Response(null, { status: 204 }),
  });
  assert.equal(await empty('/cart/clear', { method: 'DELETE' }), null);
  const file = createHttpClient({
    baseUrl: '',
    fetcher: async () =>
      new Response('file-data', {
        headers: { 'Content-Disposition': 'attachment; filename="book.pdf"' },
      }),
  });
  const result = await file('/digital-deliveries/1/download', { responseType: 'blob' });
  assert.equal(await result.blob.text(), 'file-data');
  assert.match(result.headers.get('Content-Disposition'), /book.pdf/);
});

test('network failures are readable and cancellation does not become an application error', async () => {
  const request = createHttpClient({
    baseUrl: '',
    fetcher: async () => {
      throw new TypeError('network failed');
    },
  });
  await assert.rejects(request('/products/ShowProducts'), /No pudimos conectar/);
  const controller = new AbortController();
  controller.abort();
  await assert.rejects(
    request('/products/ShowProducts', { signal: controller.signal }),
    (error) => error.name === 'AbortError',
  );
});

test('checkout navigation rejects lookalike hosts, insecure URLs and embedded credentials', () => {
  assert.ok(safeCheckoutUrl('https://www.mercadopago.com.ar/checkout/v1/redirect?order_id=test'));
  for (const url of [
    'javascript:alert(1)',
    'http://www.mercadopago.com.ar',
    'https://mercadopago.com.ar.evil.test',
    'https://evil.test',
    'https://user:password@mercadopago.com.ar',
  ])
    assert.equal(safeCheckoutUrl(url), null);
  assert.equal(safeUrl('javascript:alert(1)'), null);
});
