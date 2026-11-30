# Frontend de la tienda

Primera base con **React + JavaScript + Vite + React Router**. Se desarrolla
localmente contra el Spring Boot existente; no se publico ni se modifico el backend.
La identidad visual "tienda." es provisional y no representa un negocio definitivo.

## Levantar en Windows / PowerShell

Requiere Node 22.12 o superior (en esta maquina se verifico Node 22.23.2).
Desde la raiz del repositorio:

```powershell
cd FrontEnd
npm.cmd install
npm.cmd run dev
```

Abrir **http://localhost:5173**. El puerto se mantiene fijo para coincidir con
CORS del backend. No usar 127.0.0.1 como direccion del navegador sin agregarlo
antes a los origenes permitidos del backend.

Levantar el backend por separado en http://localhost:8080, con la configuracion
de pruebas que venimos usando. El frontend muestra un error recuperable si no
encuentra la API; no introduce productos o pedidos ficticios en la aplicacion.

## Configuracion

Sin crear archivos adicionales, el front utiliza http://localhost:8080.
Para cambiarlo, copiar `.env.example` a `.env.local` y modificar:

```dotenv
VITE_API_URL=http://localhost:8080
```

Reiniciar Vite despues de cambiar variables. Todo valor VITE_ se publica en el
navegador: nunca guardar ahi MP_ACCESS_TOKEN, JWT_ECO, claves SMTP ni otras
credenciales privadas.

Cuando quieras probar el enlace del correo, el backend admite:

```text
EMAIL_VERIFICATION_FRONTEND_URL=http://localhost:5173/verificar-correo
```

Tambien existe `/verify-email`, compatible con el ejemplo previo del backend.
La pantalla retira el token de la URL y espera una confirmacion explicita antes
de consumirlo. Se puede pegar el token manualmente mientras tanto.

## Pantallas y recorridos conectados

| Ruta                      | Comportamiento                                                                                   |
| ------------------------- | ------------------------------------------------------------------------------------------------ |
| `/`                       | Catalogo publico: busqueda, categoria escrita, tipo, precios, disponibilidad, orden y paginacion |
| `/productos/:id`          | Detalle, stock fisico y agregar al carrito; pide ingresar cuando corresponde                     |
| `/ingresar`               | Login y regreso a la pantalla que requeria la sesion                                             |
| `/registrarse`            | Registro pendiente de verificacion de correo                                                     |
| `/verificar-correo`       | Confirmacion y solicitud de reenvio                                                              |
| `/recuperar-contrasena`   | Solicitar instrucciones                                                                          |
| `/restablecer-contrasena` | Cambiar contrasena con token                                                                     |
| `/cuenta`                 | Perfil, actualizacion de datos y cierre de sesion                                                |
| `/carrito`                | Precios actuales, cantidades, quitar productos, vaciar y avisos de disponibilidad                |
| `/comprar`                | Revision del carrito, direccion estructurada para fisicos y costo de envio del backend           |
| `/pedidos`                | Listado paginado de pedidos propios                                                              |
| `/pedidos/:id`            | Detalle, pago, cancelacion cuando se permite, seguimiento y descargas                            |
| `/pago/resultado`         | Consulta el pedido despues de regresar del pago                                                  |

La creacion del pedido y el inicio del pago son acciones separadas. No se
reintentan automaticamente las escrituras y el boton se bloquea durante el envio.
Si se pierde una respuesta de creacion, revisar Mis pedidos antes de repetirla:
el backend todavia no ofrece una clave de idempotencia para crear la compra online.

Mercado Pago se abre en la misma pestana usando checkoutUrl. Solo se admite un
destino HTTPS del dominio argentino de Mercado Pago. No se utilizan credenciales
privadas en React ni se considera pagado un pedido por el parametro result=success.
El backend y su webhook determinan el estado.

El retorno opcional requiere que MP_RETURN_URL apunte a una URL **HTTPS** que sirva
este frontend en `/pago/resultado`; la URL local HTTP no cumple la validacion
existente del backend. No es obligatorio configurarlo para continuar armando
las pantallas. Sin retorno configurado se puede volver a Mis pedidos y actualizar.
No se abrio un tunel ni se cambiaron variables de Mercado Pago en esta pasada.

## Organizacion

```text
src/
  components/   Layout, componentes comunes y proteccion de navegacion
  context/      Sesion y carrito compartidos
  hooks/        Carga cancelable de recursos
  lib/          Cliente HTTP, endpoints, sesion y formatos
  pages/        Pantallas por funcionalidad
  App.jsx       Rutas
  main.jsx      Entrada y proveedores
  styles.css    Diseno adaptable y estilos comunes
```

La API esta centralizada en `src/lib/api.js`: conserva los nombres reales de
los endpoints del backend. El cliente reconoce ProblemDetail y errores por campo,
respuestas de texto (JWT), JSON, 204 y archivos. No se requiere Axios ni Redux
para esta base. No hay carpeta de productos de demostracion en el codigo de la tienda.

## Sesion y archivos

El JWT vive temporalmente en sessionStorage (solo esa pestana) con respaldo en
memoria cuando el navegador impide almacenarlo. Se limpia al salir, vencer o
recibir un 401 autenticado. No hay refresh token: al vencer se vuelve a ingresar.
Este almacenamiento es accesible a JavaScript y requiere prevenir XSS; no es
una cookie HttpOnly. La autorizacion real sigue estando en Spring Security.

El carrito lo conserva el backend. Los precios de la orden son los historicos.
Las descargas piden confirmacion, solicitan un token y envian el JWT y el permiso
por headers. El archivo se recibe como Blob para poder descargarlo con esos
headers; probar tamanos grandes y conexiones lentas al completar ese modulo.
No se permite reanudar automaticamente una descarga de un solo intento.

## Verificacion

```powershell
npm.cmd test
npm.cmd run test:e2e
npm.cmd run build
```

Las pruebas de navegador usan **Chrome instalado**, que ya esta presente en esta
maquina. Playwright inicia su propio Vite en el puerto 5173: detener una instancia
manual antes de ejecutar los tests. Las respuestas de prueba se interceptan en
el navegador; no crean cuentas ni modifican MySQL, stock o pagos reales.
Las capturas quedan en `test-results/` (ignorado por Git).

`npm.cmd run preview` sirve el build en http://localhost:4173 para inspeccion.
Para conectar esa vista con la API debe habilitarse ese origen en CORS; el
desarrollo normal usa 5173. Un futuro alojamiento debe redirigir rutas SPA a
index.html, pero no se preparo una publicacion.

## Siguientes etapas

- Probar las pantallas con tus datos reales en el entorno de pruebas.
- Definir marca, categorias y contenido visual del negocio.
- Completar administracion y sus roles, ventas presenciales, devoluciones y
  tratamiento administrativo de pagos: esos modulos permanecen en el backend.
- Completar gestion de cuenta (cambio de contrasena autenticado, recuperacion
  de cuenta desactivada y baja voluntaria) y pulir formularios/mensajes.
- Probar pagos, archivos digitales y seguimiento de punta a punta contra Spring.

Esta es una primera base funcional del recorrido del cliente; no significa que
todo el frontend del ecommerce ni su administracion esten terminados.
