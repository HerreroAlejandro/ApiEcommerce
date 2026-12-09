# ApiEcommerce

Aplicación de comercio electrónico para vender productos físicos y digitales. Incluye una tienda para clientes, un panel de administración y una API REST que gestiona el recorrido desde el carrito hasta la entrega y el reembolso.

## Funcionalidades

- **Tienda.** Catálogo con búsqueda, filtros y categorías. Carrito, registro con verificación de correo e historial de pedidos.
- **Pedidos e inventario.** Reserva de stock al crear un pedido, liberación al vencer o cancelar y seguimiento de envíos físicos.
- **Pagos.** Checkout Pro de Mercado Pago con Orders API, confirmación por webhook y verificación manual desde el pedido. Reembolsos totales o parciales y seguimiento de contracargos.
- **Entregas digitales.** Descarga desde el pedido con permisos de un solo uso, plazo de acceso y rehabilitación administrativa.
- **Administración.** Gestión de productos, carritos, usuarios y roles. Cola de pedidos, ventas presenciales, devoluciones físicas e historial de operaciones.

## Tecnologías

| Parte | Tecnologías |
| --- | --- |
| Backend | Java 17, Spring Boot, Spring Security, JWT, JPA y Maven |
| Base de datos | MySQL 8 y Flyway |
| Frontend | React, JavaScript, Vite y React Router |
| Integraciones | Mercado Pago Checkout Pro y correo SMTP |

## Instalación local

Requisitos: **JDK 17 o superior**, **MySQL 8** y **Node.js 22.12 o superior**. Los comandos siguientes están escritos para Windows y PowerShell.

### 1. Preparar la base y el backend

Creá una base vacía en MySQL:

```sql
CREATE DATABASE ecommerce
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
```

Configurá `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_ECO`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `MAIL_USERNAME` y `MAIL_PASSWORD` en el entorno del backend. Si elegiste otro nombre para la base, usalo en `DB_URL`. La [guía del backend](BackEnd/README.md#instalación-desde-una-base-vacía) explica la configuración completa.

Desde la raíz del repositorio:

```powershell
cd BackEnd
.\mvnw.cmd spring-boot:run
```

La API queda disponible en **http://localhost:8080**. En el primer arranque, Flyway aplica la migración inicial y la aplicación crea los roles y el administrador. El envío cuesta **$0** por defecto. Para habilitar pagos online en pruebas, seguí la [guía de Mercado Pago](BackEnd/PAYMENTS.md).

### 2. Iniciar el frontend

En otra terminal, desde la raíz del repositorio:

```powershell
cd FrontEnd
npm.cmd ci
npm.cmd run dev
```

Abrí **http://localhost:5173**. El frontend se conecta por defecto al backend local en el puerto 8080.

## Pruebas

- **Backend:** ejecutá `.\mvnw.cmd test` desde `BackEnd`, con las variables del backend apuntando a una base de pruebas separada.
- **Frontend:** ejecutá `npm.cmd test` para las pruebas de JavaScript y `npm.cmd run build` para compilar la aplicación.

## Documentación

- [Backend e instalación](BackEnd/README.md)
- [Frontend y configuración local](FrontEnd/README.md)
- [Pagos y reembolsos con Mercado Pago](BackEnd/PAYMENTS.md)
- [Contracargos](BackEnd/CHARGEBACKS.md)
- [Devoluciones físicas](BackEnd/RETURNS.md)
- [Ventas presenciales](BackEnd/STORE_SALES.md)
- [Verificación de correo](BackEnd/EMAIL_VERIFICATION.md)
