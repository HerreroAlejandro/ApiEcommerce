# Frontend de ApiEcommerce

Tienda y panel de administración desarrollados con **React, JavaScript, Vite y React Router**. Ambos consumen la API REST de Spring Boot.

## Instalación local

Requiere Node.js 22.12 o superior y el [backend configurado](../BackEnd/README.md#instalación-desde-una-base-vacía). Desde la raíz del repositorio, en PowerShell:

```powershell
cd FrontEnd
npm.cmd ci
npm.cmd run dev
```

Abrí **http://localhost:5173**. El frontend usa **http://localhost:8080** como URL de la API. Para cambiarla, copiá `.env.example` a `.env.local` y configurá `VITE_API_URL`. Si cambiás el origen desde el que se sirve el frontend, agregalo a `CORS_ALLOWED_ORIGINS` en el backend. Las variables con prefijo `VITE_` son públicas en el navegador.

## Tienda y cuenta

| Ruta | Función |
| --- | --- |
| `/`, `/productos/:id` | Catálogo, búsqueda, filtros y detalle de productos físicos y digitales. |
| `/ingresar`, `/registrarse`, `/verificar-correo` | Inicio de sesión, registro y verificación de correo. |
| `/recuperar-contrasena`, `/restablecer-contrasena` | Recuperación de contraseña por correo. |
| `/recuperar-cuenta`, `/reactivar-cuenta` | Recuperación y reactivación de una cuenta desactivada por su titular. |
| `/cuenta` | Perfil, cambio de contraseña y desactivación voluntaria. |
| `/carrito`, `/comprar` | Edición del carrito, dirección de envío, revisión del total y creación del pedido. |
| `/pedidos`, `/pedidos/:id` | Historial y detalle de pedidos propios, pago, cancelación según estado, seguimiento y descargas. |
| `/pago/resultado` | Consulta del estado del pedido al regresar de Mercado Pago. |

## Administración

| Pantalla | Acceso a la pantalla | Función |
| --- | --- | --- |
| `/admin/productos`, `/admin/carritos` | ADMIN, SUPPORT | Gestión de catálogo, categorías, stock, precios y carritos. |
| `/admin/pedidos`, `/admin/pedidos/:id` | ADMIN, SUPPORT, SELLER | Consultas, cola operativa y seguimiento. |
| `/admin/contracargos`, `/admin/devoluciones`, `/admin/descargas` | ADMIN, SUPPORT | Consulta de casos y acciones de gestión según el rol. |
| `/admin/ventas-presenciales` | ADMIN, SELLER | Registro de ventas ya cobradas y gestión de entregas. |
| `/admin/usuarios`, `/admin/pagos` | ADMIN | Cuentas y roles, verificación de cobros y reembolsos. |

Los permisos de cada operación los valida el backend. Por ejemplo, la verificación manual de un pago desde el detalle administrativo requiere ADMIN.

## Integraciones

- **Mercado Pago.** Crear un pedido e iniciar el pago son acciones separadas. La tienda abre Checkout Pro y consulta la API para mostrar el resultado. Si configurás `MP_RETURN_URL`, usá una URL HTTPS que sirva el frontend en `/pago/resultado`. Vite usa el dominio de esa variable para permitir el acceso al servidor de desarrollo. [Configuración de pagos](../BackEnd/PAYMENTS.md).
- **Correo.** Para incluir un enlace de verificación en el mensaje, configurá `EMAIL_VERIFICATION_FRONTEND_URL=http://localhost:5173/verificar-correo` en el backend. [Verificación de correo](../BackEnd/EMAIL_VERIFICATION.md).
- **Descargas.** El frontend solicita un permiso de un solo uso y envía ese permiso junto al JWT al descargar. El backend controla el plazo, los intentos disponibles y la revocación del acceso.

## Organización y verificación

Las pantallas están en `src/pages` y las rutas en `src/App.jsx`. `src/lib/api.js` concentra las llamadas al backend. `src/context` mantiene la sesión y el carrito compartidos entre pantallas. El JWT se guarda en `sessionStorage` de la pestaña y el cliente HTTP lo envía como token Bearer.

```powershell
npm.cmd test
npm.cmd run test:e2e
npm.cmd run build
```

Playwright requiere Chrome instalado e inicia Vite en el puerto 5173. Liberá ese puerto antes de ejecutar las pruebas. Los escenarios de navegador usan respuestas simuladas de la API y las capturas se guardan en `test-results/`.

`npm.cmd run preview` sirve el build en **http://localhost:4173**. Para usarlo con la API, agregá ese origen a CORS. En un hosting, configurá las rutas de React para que se resuelvan con `index.html`.
