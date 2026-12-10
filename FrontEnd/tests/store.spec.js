import { test, expect } from '@playwright/test';

// Only browser tests use these fixtures. The application always calls the real API.
const products = [
  {
    idProduct: 1,
    nameProduct: 'Libro de prueba',
    priceProduct: 12000,
    category: 'Libros',
    type: 'PHYSICAL',
    stockProduct: 4,
    description: 'Una descripción para verificar el detalle.',
  },
  {
    idProduct: 2,
    nameProduct: 'Curso de prueba',
    priceProduct: 8000,
    category: 'Cursos',
    type: 'DIGITAL',
    stockProduct: null,
    description: 'Contenido digital de prueba.',
  },
  {
    idProduct: 3,
    nameProduct: 'Agenda de prueba',
    priceProduct: 5500,
    category: 'Papelería',
    type: 'PHYSICAL',
    stockProduct: 0,
    description: 'Producto agotado.',
  },
  {
    idProduct: 4,
    nameProduct: 'Guía de prueba',
    priceProduct: 3500,
    category: 'Libros',
    type: 'DIGITAL',
    stockProduct: null,
    description: 'Una guía digital.',
  },
];
const token = `test.${Buffer.from(JSON.stringify({ sub: 'test@example.com', exp: Math.floor(Date.now() / 1000) + 1800 })).toString('base64url')}.test`;

async function backend(page, { authenticated = false, paid = false } = {}) {
  const calls = [];
  let cart = [];
  if (authenticated)
    await page.addInitScript((value) => sessionStorage.setItem('ecommerce.session', value), token);
  await page.route('**/api/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname.replace(/^\/api/, '');
    const headers = {
      'Access-Control-Allow-Origin': 'http://localhost:5173',
      'Access-Control-Allow-Headers': 'authorization,content-type,x-download-token',
      'Access-Control-Allow-Methods': 'GET,POST,PUT,PATCH,DELETE,OPTIONS',
    };
    const json = (body) => route.fulfill({ json: body, headers });
    if (request.method() === 'OPTIONS') return route.fulfill({ status: 204, headers });
    calls.push({
      path,
      method: request.method(),
      body: request.postDataJSON?.(),
      headers: request.headers(),
      query: Object.fromEntries(url.searchParams),
    });
    if (path === '/users/login')
      return route.fulfill({ body: token, contentType: 'text/plain', headers });
    if (path === '/users/profile')
      return json({
        id: 7,
        firstName: 'Ana',
        lastName: 'Prueba',
        email: 'test@example.com',
        phone: '1123456789',
      });
    if (path === '/products/ShowProducts') {
      const filtered = products.filter(
        (product) =>
          (!url.searchParams.get('type') || product.type === url.searchParams.get('type')) &&
          (!url.searchParams.get('name') ||
            product.nameProduct.toLowerCase().includes(url.searchParams.get('name').toLowerCase())),
      );
      return json({ content: filtered, totalElements: filtered.length, totalPages: 1 });
    }
    if (path.startsWith('/products/GetProductById/'))
      return json(products.find((product) => String(product.idProduct) === path.split('/').at(-1)));
    if (path === '/cart/getMyCart')
      return json({ itemsCart: cart, total: cart.reduce((sum, item) => sum + item.subtotal, 0) });
    if (path === '/cartItem/addItemToCart') {
      const product = products.find(
        (item) => item.idProduct === Number(url.searchParams.get('productId')),
      );
      cart = [
        {
          idCartItem: 10,
          productId: product.idProduct,
          nameProduct: product.nameProduct,
          priceProduct: product.priceProduct,
          type: product.type,
          stockProduct: product.stockProduct,
          amountCartItem: 1,
          active: true,
          subtotal: product.priceProduct,
        },
      ];
      return route.fulfill({ status: 204, headers });
    }
    if (path === '/orders/shipping-rate') return json({ shippingCost: 0 });
    if (path === '/orders/createOrder') {
      cart = [];
      return json({ idOrder: 10 });
    }
    if (path === '/orders/10')
      return json({
        idOrder: 10,
        purchaseDateOrder: '2026-11-14T12:00:00',
        expiresAt: '2099-11-14T12:30:00',
        totalOrder: 12000,
        itemsSubtotal: 12000,
        shippingCost: 0,
        orderStatus: 'PENDING',
        paymentStatus: paid ? 'PAID' : 'PENDING',
        itemsOrder: [
          {
            idOrderItem: 1,
            productName: 'Libro de prueba',
            amountOrderItem: 1,
            priceOrderItem: 12000,
            subtotal: 12000,
          },
        ],
      });
    if (path === '/orders/10/digital-deliveries') return json([]);
    if (path === '/users/register')
      return route.fulfill({ status: 201, body: 'Cuenta pendiente', headers });
    if (path === '/users/email-verification/confirm')
      return route.fulfill({ body: 'Correo verificado', headers });
    return route.fulfill({
      status: 404,
      json: { detail: 'Ruta no simulada en esta prueba' },
      headers,
    });
  });
  return calls;
}

test('catalogue filters, navigation and physical availability use the API contract', async ({
  page,
}) => {
  const calls = await backend(page);
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Libro de prueba' })).toBeVisible();
  expect(
    calls.find((call) => call.path === '/products/ShowProducts').headers.authorization,
  ).toBeUndefined();
  await page.getByRole('button', { name: 'Digitales', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Curso de prueba' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Libro de prueba' })).toHaveCount(0);
  await page.getByRole('button', { name: 'Todos los productos' }).click();
  await page.getByRole('heading', { name: 'Agenda de prueba' }).click();
  await expect(page.getByText('Sin stock por el momento')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Agregar al carrito' })).toBeDisabled();
});

test('login redirects to the intended product, then cart and structured shipping create an order', async ({
  page,
}) => {
  const calls = await backend(page);
  await page.goto('/productos/1');
  await page.getByRole('button', { name: 'Agregar al carrito' }).click();
  await expect(page).toHaveURL(/ingresar/);
  await page.getByLabel('Correo electrónico').fill('test@example.com');
  await page.getByLabel('Contraseña', { exact: true }).fill('Password123');
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await expect(page).toHaveURL(/productos\/1/);
  await page.getByRole('button', { name: 'Agregar al carrito' }).click();
  await expect(page.getByText('Agregado al carrito.')).toBeVisible();
  await page.getByRole('link', { name: 'Ver carrito', exact: true }).click();
  await page.getByRole('link', { name: 'Continuar compra' }).click();
  for (const [label, value] of [
    ['Nombre de quien recibe', 'Ana Prueba'],
    ['Teléfono de contacto', '1123456789'],
    ['Calle', 'Belgrano'],
    ['Número', '123'],
    ['Ciudad', 'Burzaco'],
    ['Provincia / región', 'Buenos Aires'],
    ['Código postal', '1852'],
  ])
    await page.getByLabel(label, { exact: true }).fill(value);
  await page.getByRole('button', { name: 'Crear pedido' }).click();
  await expect(page.getByRole('heading', { name: 'Pedido #10' })).toBeVisible();
  const created = calls.filter((call) => call.path === '/orders/createOrder');
  expect(created).toHaveLength(1);
  expect(created[0].body.shippingAddress.city).toBe('Burzaco');
  expect(created[0].headers.authorization).toBe(`Bearer ${token}`);
});

test('verification never consumes the URL token until the user confirms', async ({ page }) => {
  const calls = await backend(page);
  await page.goto(`/verify-email?token=${'a'.repeat(43)}`);
  await expect(page.getByRole('heading', { name: 'Verificá tu correo' })).toBeVisible();
  await expect(page).toHaveURL(/\/verify-email$/);
  expect(calls.filter((call) => call.path.endsWith('/confirm'))).toHaveLength(0);
  await page.getByRole('button', { name: 'Confirmar correo' }).click();
  await expect(page.getByText('Correo verificado. Ya podés ingresar a tu cuenta.')).toBeVisible();
  expect(calls.find((call) => call.path.endsWith('/confirm')).body.token).toHaveLength(43);
});

test('payment return ignores success in the URL and displays the backend pending state', async ({
  page,
}) => {
  await backend(page, { authenticated: true });
  await page.addInitScript(() => sessionStorage.setItem('ecommerce.checkoutOrder', '10'));
  await page.goto('/pago/resultado?result=success');
  await expect(page.getByText('Pago pendiente', { exact: true })).toBeVisible();
  await expect(page.getByText('Pagado', { exact: true })).toHaveCount(0);
});

test('login resumes the payment return even when the order reference is unavailable', async ({ page }) => {
  await backend(page);
  await page.goto('/pago/resultado?result=success');
  await expect(page).toHaveURL(/\/ingresar$/);
  await page.getByLabel('Correo electrónico').fill('test@example.com');
  await page.getByLabel('Contraseña', { exact: true }).fill('Password123');
  await page.getByRole('button', { name: 'Ingresar', exact: true }).click();
  await expect(page).toHaveURL(/\/pago\/resultado\?result=success$/);
  await page.getByRole('link', { name: 'Consultar mis pedidos' }).click();
  await expect(page).toHaveURL(/\/pedidos$/);
});

test('unavailable API has a useful error and mobile pages do not overflow', async ({ page }) => {
  await page.route('**/api/**', (route) => route.abort());
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/');
  await expect(page.getByRole('alert')).toContainText('No pudimos conectar');
  await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(
    true,
  );
});

test('desktop and mobile catalogue layouts remain usable', async ({ page }) => {
  await backend(page);
  const errors = [];
  page.on('pageerror', (error) => errors.push(error.message));
  await page.setViewportSize({ width: 1440, height: 1100 });
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Libro de prueba' })).toBeVisible();
  await page.screenshot({ path: 'test-results/catalog-desktop.png', fullPage: true });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({ path: 'test-results/catalog-mobile.png', fullPage: true });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(
    true,
  );
  expect(errors).toEqual([]);
});
