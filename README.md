# MYF Perfumes â€” Sistema final de ventas, inventario, tienda y decants

Sistema web de **MYF Perfumes** basado en microservicios con Java 21, Spring Boot, Spring Cloud API Gateway, SQL Server, RabbitMQ, JWT, HTML/CSS/JavaScript y Docker.

La versiÃ³n final incluye dos interfaces separadas:

- **Tienda cliente:** `http://localhost:5501/index.html`
- **Panel administrativo:** `http://localhost:5501/admin.html`

## Funcionalidades principales

### Tienda cliente
- CatÃ¡logo real obtenido desde Product Service.
- BÃºsqueda por perfume o marca.
- Filtros por marca, gÃ©nero y tipo de presentaciÃ³n.
- Botellas completas y decants fijos de 10 ml y 5 ml como presentaciones del mismo perfume.
- Stock de botellas y volumen disponible para decants consultado desde Inventory Service.
- Carrito persistente en el navegador.
- ValidaciÃ³n de stock en frontend y **revalidaciÃ³n obligatoria en backend**.
- El checkout requiere sesión de cliente, recalcula precios en backend y no acepta descuentos enviados por el cliente.
- Checkout y creaciÃ³n de pedido real.
- Registro de cliente, mÃ©todo de pago, direcciÃ³n y notas.

### Panel administrativo
- Login con JWT.
- Dashboard.
- CRUD de productos.
- ConfiguraciÃ³n de botella y decants por perfume.
- Inventario de botellas cerradas.
- Inventario en mililitros para botellas abiertas destinadas a decants.
- AcciÃ³n **Abrir botella para decants**: descuenta una botella cerrada y suma automÃ¡ticamente su volumen al stock en ml.
- Registro de venta directa.
- Pedidos y cambio de estado.
- CancelaciÃ³n con reintegro de inventario.
- Clientes.
- Alertas de stock y de volumen bajo.
- Reportes de ventas, botellas y decants.

## Arquitectura

```text
Tienda y panel administrativo
        |
        v
API Gateway :8080 (publicado en :8088)
  | Auth :8081      | Product :8082
  | Inventory + Alertas :8083
  | Sales + Reportes :8084
        |
        + RabbitMQ :5673 / :15673
        + seis bases SQL Server independientes
```

Alertas se ejecuta dentro del proceso de Inventory y persiste en `MYF_Alerta_DB`. Reportes se ejecuta dentro del proceso de Sales y persiste en `MYF_Reporte_DB`. Se mantienen las seis bases separadas; Docker ya no construye ni inicia contenedores Java independientes para Alert y Report.

| Proceso de aplicación | Puerto interno | Bases utilizadas (puerto SQL del host) |
|---|---:|---|
| Auth | 8081 | `MYF_Auth_DB` (14331) |
| Product | 8082 | `MYF_Producto_DB` (14332) |
| Inventory + Alertas | 8083 | `MYF_Inventario_DB` (14333), `MYF_Alerta_DB` (14335) |
| Sales + Reportes | 8084 | `MYF_Venta_DB` (14334), `MYF_Reporte_DB` (14336) |
| Gateway | 8080 / host 8088 | — |

## RabbitMQ como BUS de eventos

Exchange principal: `myf.events`

Eventos utilizados:

- `stock.low`
- `stock.recovered`
- `sale.created`
- `order.created`
- `order.cancelled`

Ejemplo del flujo:

```text
Compra â†’ Sales Service â†’ Inventory Service
                         â”‚
                         â”œâ”€ descuenta botella o ml
                         â”‚
                         â””â”€ stock.low â†’ RabbitMQ â†’ Alert Service

Sales Service â”€â”€ sale.created â†’ RabbitMQ â†’ Report Service
```

## Modelo de decants

Cada perfume tiene exactamente tres presentaciones:

- Botella completa: volumen editable.
- Decant de 10 ml: volumen fijo.
- Decant de 5 ml: volumen fijo.

El inventario diferencia:

- `stockActual`: botellas cerradas.
- `stockDecant10` y `stockDecant5`: cantidades exactas de decants preparados.
- `volumenDecantMl`: mililitros disponibles de una botella abierta para decants.

Al preparar unidades de 10 o 5 ml, el sistema descuenta el volumen correspondiente de `volumenDecantMl` y registra ambos movimientos. El administrador también puede abrir una botella manualmente desde Inventario. En una venta se consume primero el stock preparado; cualquier cantidad faltante se completa desde los ml libres y, si estos no alcanzan, se abren automáticamente las botellas cerradas necesarias. Cada apertura queda registrada y notifica al administrador.

## Requisitos

- Docker Desktop con Docker Compose v2 para ejecutar el sistema completo.
- Java 21 y Maven 3.9+ solo para ejecutar pruebas o depurar servicios fuera de Docker.
- PowerShell en Windows para los scripts incluidos.

El flujo soportado para el sistema completo es Docker Compose desde esta carpeta exterior. No requiere instalar SQL Server Express ni iniciar servicios Java manualmente.

## Inicialización y bases de datos

El inicio recomendado para desarrollo local es el stack Docker Compose completo. Crea seis contenedores SQL Server con volúmenes persistentes, aplica el esquema si todavía no existe y levanta los seis servicios backend, Gateway, frontend, RabbitMQ, Prometheus y Grafana. Este SQL Server es independiente de una instancia SQL Server Express instalada en Windows.

1. Inicia Docker Desktop.
2. Si falta `.env`, copia `.env.example` como `.env` y ajusta las credenciales.
3. En PowerShell desde esta carpeta, ejecuta:

```powershell
   .\run-all.ps1
```

Al finalizar, el script espera a que Gateway y el frontend respondan e imprime estos enlaces:

- Tienda: `http://localhost:5501/index.html`
- Administrador: `http://localhost:5501/admin.html`
- Swagger: `http://localhost:8088/swagger-ui.html`

Los puertos del frontend, Gateway y RabbitMQ se pueden cambiar en `.env` con `FRONTEND_HOST_PORT`, `GATEWAY_HOST_PORT`, `RABBITMQ_HOST_PORT` y `RABBITMQ_MANAGEMENT_HOST_PORT`. Los datos se conservan en volúmenes de Docker al detener el stack con `.\stop-all.ps1`. No uses `docker compose down -v`, porque borra las bases y datos persistentes.

### Monitoreo y Swagger desde una VM de Google Cloud

Grafana (`3001`), Prometheus (`9090`) y Gateway/Swagger (`8088`) se enlazan a `127.0.0.1` en el host para no exponerlos directamente a Internet. Para abrirlos desde tu computadora, crea un túnel SSH local con Google Cloud CLI:

```powershell
gcloud compute ssh NOMBRE_VM --project ID_PROYECTO --zone us-central1-f -- -N -L 3001:127.0.0.1:3001 -L 9090:127.0.0.1:9090 -L 8088:127.0.0.1:8088
```

Mientras ese comando siga ejecutándose, abre en tu computadora:

- Grafana: `http://localhost:3001` (usuario y contraseña definidos por `GRAFANA_USER` y `GRAFANA_PASSWORD` en `.env`).
- Prometheus: `http://localhost:9090`.
- Swagger consolidado: `http://localhost:8088/swagger-ui.html`.

No abras estos puertos en las reglas de firewall de Google Cloud. En el panel administrativo, la pestaña **Seguridad** permite cambiar la contraseña del administrador autenticado. Después de más de tres contraseñas incorrectas (al cuarto intento), la cuenta se bloquea por una hora para clientes y por 24 horas para administradores; un inicio correcto reinicia el contador.

El usuario inicial adicional `ADMIN1` se crea solo si `ADMIN1_PASSWORD` está configurado en el `.env` privado antes de iniciar Auth. Debe tener entre 8 y 72 caracteres. No pongas esa contraseña en el código ni subas `.env` al repositorio. La inicialización no reemplaza la contraseña de un usuario `ADMIN1` que ya exista.

### Recuperación de contraseña por correo

La tienda y el acceso administrativo permiten solicitar un código de seis dígitos, válido por 10 minutos y de un solo uso. Primero se valida el código; solo entonces se habilita el formulario para cambiar la contraseña. Auth lo guarda como hash, limita las solicitudes a tres por hora por cuenta y bloquea el código tras cinco intentos incorrectos. Configura el envío SMTP en el `.env` privado:

```dotenv
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=tu-cuenta@gmail.com
MAIL_PASSWORD=tu-nueva-contraseña-de-aplicación
```

Para Gmail, usa una contraseña de aplicación; no uses la contraseña normal de la cuenta. Nunca guardes estas credenciales en el repositorio ni compartas el archivo `.env`.

Para actualizar un despliegue existente, conserva su `.env` y ejecuta desde la carpeta del proyecto después de copiar la versión nueva: `docker compose up --force-recreate db-init-auth` para aplicar y observar la migración compatible con datos existentes, seguido de `docker compose up -d --build auth gateway frontend`. No elimines los volúmenes de SQL Server.

La nueva venta administrativa guarda el celular del cliente y los reportes agrupan las presentaciones por perfume. Para aplicar el cambio de esquema sin borrar ventas, ejecuta `docker compose up --force-recreate db-init-sales` y luego `docker compose up -d --build auth gateway sales frontend`. Reportes está integrado en el contenedor `sales`, que incorpora sus fuentes durante la construcción. El script de inicialización de ventas es idempotente y conserva los volúmenes existentes.

Para desplegar los costos de botella y los cambios de pedidos e inventario, conserva los volúmenes y aplica los scripts idempotentes de Producto e Inventario; luego reconstruye los servicios afectados:

```powershell
docker compose up --force-recreate db-init-product
docker compose up --force-recreate db-init-inventory
docker compose up -d --build product inventory gateway frontend
```

El costo de botella se registra al crear un producto. En productos existentes que aún no lo tienen, se permite completarlo una sola vez; una vez guardado no es editable. El costo de envío del pedido se distribuye entre las botellas completas. Los atomizadores de 5 ml cuestan S/ 2.00 y los de 10 ml S/ 2.50, incluida su etiqueta; se descuentan al preparar decants. El reporte calcula el costo estimado por decant usando un rendimiento del 95% (merma del 5%). No borres los volúmenes ni ejecutes los scripts `Reset_*_Database.sql` para aplicar esta actualización.

Los siguientes scripts `Reset_*_Database.sql` son destructivos. Ejecútalos solo si quieres borrar y recrear esa base en una instancia SQL Server a la que estés conectado:

- `database/Reset_Auth_Database.sql`
- `database/Reset_Product_Database.sql`
- `database/Reset_Inventory_Database.sql`
- `database/Reset_Sales_Database.sql`
- `database/Reset_Alert_Database.sql`
- `database/Reset_Report_Database.sql`

Para los contenedores del stack principal se usan los scripts `Create_*_Database.sql`, que no eliminan las bases existentes en sus volúmenes.

## Inicialización en Windows

1. Inicie Docker Desktop.
2. Si todavÃ­a no existe `.env`, copie `.env.example` a `.env` y configure credenciales locales. No sobrescriba un `.env` existente.
3. Desde PowerShell, en la raÃ­z exterior del repositorio, ejecute:

```powershell
.\run-all.ps1
```

Si la polÃ­tica de PowerShell bloquea los scripts, usa el comando equivalente:

```powershell
docker compose --project-name myf_perfumes_sistema_final_2026 --file .\docker-compose.yml --env-file .\.env up -d --build
```

El script valida la configuraciÃ³n y construye/inicia el stack de esta carpeta. Los seis trabajos `db-init-*` crean cada base solo cuando falta. Los contenedores usan nombres internos de servicio (`product-db`, `inventory-db`, `alert-db`, `report-db`, etc.) para comunicarse; el frontend reenvía `/api` a Gateway en Docker.

Direcciones locales:

- Tienda: `http://localhost:5501/index.html`
- Administrador: `http://localhost:5501/admin.html`
- API y Swagger consolidado: `http://localhost:8088/swagger-ui.html`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3001` (usuario `admin`; contraseÃ±a configurada en `.env`)
- RabbitMQ: `http://localhost:15673`

Para consultar estado y registros:

```powershell
docker compose --project-name myf_perfumes_sistema_final_2026 ps
docker compose --project-name myf_perfumes_sistema_final_2026 logs -f gateway
```

Para detener los contenedores sin borrar datos:

```powershell
.\stop-all.ps1
```

El SQL Server, Prometheus y Grafana usan volÃºmenes persistentes. No ejecute `docker compose down -v`, porque borrarÃ­a los datos guardados.

## Acceso a las APIs

Usa el Gateway publicado en `http://localhost:8088`; los puertos HTTP de los microservicios no se publican al host.

Sin JWT se permiten el inicio de sesión/registro de cuentas y las lecturas públicas del catálogo:

```text
POST /api/auth/login/cliente
POST /api/auth/register/cliente
GET  /api/productos
GET  /api/productos/{id}
GET  /api/ventas/mis-pedidos
```

El catálogo público incluye IDs de producto y presentación, omite costos/estados internos y no expone cantidades de inventario. `POST /api/ventas/checkout` requiere el JWT del rol `CLIENTE`; `UsuarioId` se toma del token. Todos los pedidos creados desde la tienda se registran como delivery y requieren dirección, incluso si el cliente altera manualmente la solicitud. Los pedidos guardan la referencia de usuario y los datos del cliente se consultan en Auth. `GET /api/ventas/mis-pedidos` requiere JWT de cliente y devuelve únicamente las compras asociadas al ID del token. En la tienda, el voucher descargable se muestra solo después de que administración marque el pago como `PAGADO`; se descarga como HTML imprimible, que puede guardarse como PDF desde el navegador.
Todas las operaciones administrativas requieren iniciar sesiÃ³n y enviar un JWT del rol `ADMIN` en `Authorization: Bearer <token>`. Esto incluye inventario, alertas, ventas, reportes, clientes, categorÃ­as y marcas. Los productos se pueden administrar en `GET /api/admin/productos`, que incluye productos activos e inactivos. Para activar/desactivar un producto usa `PUT /api/productos/{id}/estado` con `{"estado":"ACTIVO"}` o `{"estado":"INACTIVO"}`; no se elimina el historial.
El panel administrativo puede consultar un cliente registrado por DNI con `GET /api/clientes/dni/{dni}`. La búsqueda requiere un JWT de `ADMIN` y solo devuelve cuentas con rol `CLIENTE`.
El cliente autenticado puede consultar y actualizar sus datos con `GET` y `PUT /api/clientes/mi-perfil`, confirmando su contraseña actual; el cambio de contraseña se realiza con `PUT /api/clientes/mi-perfil/contrasena`, proporcionando contraseña actual, nueva y confirmación. El Gateway limita estas rutas al usuario dueño del token.

La API valida tambiÃ©n en el servidor los precios, costos, volÃºmenes y cantidades: rechaza valores negativos; el stock configurado puede ser cero, mientras que los movimientos y artÃ­culos de venta requieren una cantidad mayor que cero.

DespuÃ©s de esta actualizaciÃ³n, vuelve a iniciar sesiÃ³n para obtener un token con la informaciÃ³n de rol.

## Ejemplo de producto con presentaciones

```json
{
  "categoriaId": 1,
  "marcaId": 1,
  "codigo": "PERF-KHAMRAH-DUKHAN",
  "nombre": "Khamrah Dukhan",
  "descripcion": "Fragancia intensa y especiada",
  "notasSalida": "Bergamota",
  "notasCorazon": "Rosa",
  "notasFondo": "Vainilla",
  "genero": "UNISEX",
  "imagenUrl": null,
  "presentaciones": [
    {"tipo":"BOTELLA","volumenMl":100,"precio":170},
    {"tipo":"DECANT_10ML","volumenMl":10,"precio":28},
    {"tipo":"DECANT_5ML","volumenMl":5,"precio":15}
  ]
}
```
## Ejemplo de inventario

Los mínimos no se guardan ni se editan: el panel marca como mínimo el inventario positivo de hasta 2 botellas, 2 decants de 10 ml y 4 decants de 5 ml; cero se muestra como agotado. El umbral del volumen libre continúa siendo 20 ml.

```json
POST /api/inventario/1/configurar
{
  "stockActual": 3,
  "volumenDecantMl": 85,
  "costoUnitarioUnd": 120,
  "costoUnitarioMl": 1.20
}
```

Para preparar decants se usa `POST /api/inventario/{id}/decant/stock/entrada`, enviando cantidad, tipo y presentación; el volumen libre se reduce automáticamente. El ajuste general se realiza con `POST /api/inventario/{id}/general/ajustar` y requiere motivo, que queda en cada movimiento generado. Los movimientos usan `UND` o `ML`; la preparación y los ajustes de decants también se registran en el historial.

## Ejemplo de checkout

La tienda requiere una sesión de cliente. El Gateway valida el JWT y toma `UsuarioId` del token; no se reciben datos duplicados del cliente en la venta.

```json
POST /api/ventas/checkout
Authorization: Bearer <token de CLIENTE>
{
  "descuento": 0,
  "metodoPago": "YAPE",
  "observacion": "Entrega por la tarde",
  "canal": "WEB",
  "tipoEntrega": "DELIVERY",
  "items": [
    {"productoId": 1, "presentacionId": 2, "cantidad": 2}
  ]
}
```

Si la presentación 2 es un decant de 10 ml, una cantidad de 2 consume primero las unidades preparadas de esa presentación, luego los ml libres y abre botellas selladas solo si todavía falta volumen. La venta y las aperturas registran `PresentacionId` y `ReferenciaVentaId` en el historial de inventario.

## Venta administrativa y datos del comprador

Al registrar una venta directa, el panel busca el DNI en Auth y completa nombre, apellido, correo y dirección cuando existe. Si no está registrado, se pueden ingresar esos datos manualmente; la dirección es opcional. La información se guarda como una copia del comprador en la venta y no crea automáticamente una cuenta de acceso.

```json
POST /api/ventas
Authorization: Bearer <token de ADMIN>
{
  "descuento": 0,
  "metodoPago": "EFECTIVO",
  "canal": "ADMIN",
  "cliente": {
    "nombre": "Ana",
    "apellido": "Pérez",
    "dni": "12345678",
    "correo": "ana@example.com",
    "direccion": null
  },
  "items": [
    {"productoId": 1, "presentacionId": 2, "cantidad": 1}
  ]
}
```
## Estados de pedido

- PENDIENTE
- CONFIRMADO
- PREPARANDO
- LISTO
- ENTREGADO
- CANCELADO

Una cancelación reintegra al inventario las botellas o las unidades exactas de decant vendidas, una sola vez.

## Swagger

En Docker, abre Swagger UI por el Gateway: `http://localhost:8088/swagger-ui.html`. El host solo publica el Gateway; 8081-8084 son puertos internos de los contenedores. Las solicitudes de **Try it out** usan el Gateway y conservan la validación JWT.

El selector de Swagger contiene seis documentos separados, servidos por estos procesos internos:

- Auth: `8081`; Product: `8082`.
- Inventory y Alertas: `8083` (un solo proceso; documentos separados).
- Sales y Reportes: `8084` (un solo proceso; documentos separados).
- Gateway: `8080` dentro de Docker, publicado como `8088` en el host.

Alertas y Reportes no usan procesos ni puertos 8085/8086 en el stack Docker consolidado. Sus especificaciones OpenAPI se publican respectivamente en `/v3/api-docs/alerts` y `/v3/api-docs/reports` a través del Gateway.

Para comprobar cada documento JSON sin la interfaz Swagger:

- `http://localhost:8088/v3/api-docs/auth`
- `http://localhost:8088/v3/api-docs/products`
- `http://localhost:8088/v3/api-docs/inventory`
- `http://localhost:8088/v3/api-docs/alerts`
- `http://localhost:8088/v3/api-docs/sales`
- `http://localhost:8088/v3/api-docs/reports`

La documentaciÃ³n de los seis servicios estÃ¡ en:

- `http://localhost:8088/swagger-ui.html`

Alertas y reportes aparecen en sus propias secciones. Las operaciones administrativas aparecen con el esquema `bearerAuth` (HTTP Bearer, JWT) y ademÃ¡s requieren rol `ADMIN`.

Para probar operaciones administrativas:

1. Ejecuta `POST /api/auth/login/admin` desde Swagger con `usuario: admin` y la contraseÃ±a administrativa configurada.
2. Copia el valor `token` de la respuesta.
3. Pulsa **Authorize**, pega el token y confirma; Swagger adjuntarÃ¡ la autorizaciÃ³n a las operaciones protegidas.
4. Las consultas de catálogo y los endpoints de inicio de sesión/registro son públicos. `POST /api/ventas/checkout` y las rutas de perfil requieren JWT de `CLIENTE`; subir un comprobante permite al cliente dueño del pedido o a un `ADMIN`. Las demás rutas administrativas requieren JWT de `ADMIN`.

El botÃ³n **Authorize** solo envÃ­a el token al probar las operaciones; la autorizaciÃ³n real sigue aplicÃ¡ndose en el API Gateway.

## Prometheus y Grafana

`run-all.ps1` inicia Prometheus y Grafana junto con RabbitMQ. Prometheus recolecta las mÃ©tricas Actuator de los seis servicios y del Gateway.

- Grafana: `http://localhost:3001` por defecto (usuario `admin`; contraseÃ±a de `GRAFANA_PASSWORD` en `.env`). Cambia `GRAFANA_PORT` en `.env` para usar otro puerto del equipo anfitriÃ³n.
- Prometheus: `http://localhost:9090`
- Prometheus recolecta internamente las mÃ©tricas de los servicios y del Gateway; los puertos HTTP de los microservicios no estÃ¡n publicados al host.

El datasource de Prometheus y el dashboard `MYF Perfumes - Servicios` se cargan automÃ¡ticamente en Grafana. Los volÃºmenes Docker conservan historial de mÃ©tricas y configuraciÃ³n del dashboard.

## Publicar la tienda en Netlify con Cloudflare Tunnel

Netlify publica Ãºnicamente los archivos estÃ¡ticos del frontend. Cloudflare Tunnel conecta un hostname HTTPS con el Nginx del contenedor `frontend`; ese Nginx entrega imÃ¡genes/comprobantes y reenvÃ­a `/api/` al Gateway. No abras ni reenvÃ­es al router los puertos de SQL Server, RabbitMQ ni los microservicios.

1. En Cloudflare Zero Trust, crea un tÃºnel administrado y agrega una ruta pÃºblica como `api.tudominio.com` hacia `http://frontend:80`. Usa el token del tÃºnel en `CLOUDFLARE_TUNNEL_TOKEN` dentro del `.env` local; no lo subas a Git.
2. Despliega este repositorio en Netlify con la configuraciÃ³n de [netlify.toml](./netlify.toml). En las variables de entorno del sitio configura `MYF_API=https://api.tudominio.com` (reemplaza el hostname por el de tu ruta Cloudflare) y vuelve a desplegar. El build genera `frontend/runtime-config.js`; la variable es una URL pÃºblica, no un secreto.
3. En `.env`, agrega el origen exacto del sitio Netlify a `CORS_ALLOWED_ORIGINS`, separado por comas y sin rutas, por ejemplo `http://localhost:5501,https://tu-sitio.netlify.app`.
4. Desde PowerShell, inicia/actualiza el Gateway y el tÃºnel:

   ```powershell
   docker compose --project-name myf_perfumes_sistema_final_2026 --file .\docker-compose.yml --env-file .\.env --profile cloudflare up -d --build gateway cloudflared
   ```

El backend y el tÃºnel deben permanecer activos en la PC para que la tienda pÃºblica pueda consultar el catÃ¡logo. Las imÃ¡genes y comprobantes siguen dependiendo del volumen local `uploads`. `runtime-config.js` conserva el comportamiento local para Docker; no pongas el token de Cloudflare en Netlify ni en archivos versionados.

Netlify aplica los encabezados HTTP definidos en `frontend/_headers`, incluida una CSP obligatoria. Los scripts quedan limitados al mismo origen; los estilos inline siguen permitidos por el HTML existente. Se usan fuentes del sistema para evitar depender de Google Fonts. Mientras se utilice Quick Tunnel, las conexiones e imÃ¡genes de la API se permiten desde `*.trycloudflare.com`; si cambia el mecanismo/hostname del tÃºnel, ajusta esos orÃ­genes y vuelve a desplegar. Estas reglas aplican a los archivos estÃ¡ticos de Netlify, no a las respuestas del API que pasan por Cloudflare Tunnel.

## Pruebas unitarias JUnit

Las pruebas Java estÃ¡n en `src/test/java` de los cinco mÃ³dulos:

- Gateway: `gateway-service/src/test/java/com/myf/gateway/JwtGatewayFilterTest.java`
- AutenticaciÃ³n: `auth-service/src/test/java/com/myf/auth/service/AuthServiceTest.java`
- Productos: `product-service/src/test/java/com/myf/product/service/ProductoServiceTest.java`
- Inventario: `inventory-service/src/test/java/com/myf/inventory/service/InventarioServiceTest.java`
- Alertas: `alert-service/src/test/java/com/myf/alert/service/AlertListenerTest.java`
- Ventas: `sales-service/src/test/java/com/myf/sales/service/VentaServiceTest.java`
- Reportes: `report-service/src/test/java/com/myf/report/service/ReportListenerTest.java`

Desde PowerShell, situado en la raÃ­z exterior del repositorio, ejecuta el comando del servicio que quieres probar. Por ejemplo:

```powershell
mvn -pl inventory-service test
```

Para ejecutar otro servicio, reemplaza `inventory-service` por `gateway-service`, `auth-service`, `product-service`, `sales-service`, `alert-service` o `report-service`. Cada comando ejecuta pruebas del mÃ³dulo seleccionado y genera evidencia independiente. No requiere iniciar SQL Server ni RabbitMQ porque las dependencias externas se simulan. Surefire escribe archivos XML y TXT en `target/surefire-reports/` del mÃ³dulo; se regeneran en cada ejecuciÃ³n y no se conservan en Git. El [informe de pruebas](UNIT-TEST-REPORT.md) resume los mÃ³dulos y comandos.

## Entorno desechable para integraciÃ³n

Para iniciar SQL Server y RabbitMQ aislados de la base principal:

```powershell
.\integration-env-start.ps1
```

Este entorno usa SQL Server en `localhost:14330` con las cuatro bases de negocio y RabbitMQ en `localhost:5673`. Para retirarlo, ejecuta `.\integration-env-stop.ps1`; no afecta los contenedores ni los volÃºmenes de la aplicaciÃ³n principal.

## Prueba rÃ¡pida

Con todos los servicios encendidos:

```powershell
.\smoke-test.ps1
```

El script comprueba login, catÃ¡logo pÃºblico, inventario y dashboard.

## Seguridad

Para producciÃ³n:

- Cambiar `JWT_SECRET`.
- Cambiar contraseÃ±a SQL Server.
- Cambiar credenciales RabbitMQ.
- Cambiar contraseÃ±a del usuario administrador.
- Usar HTTPS.
- Restringir CORS a los dominios reales.
- No subir `.env` a Git.

`.env` ya estÃ¡ contemplado en `.gitignore`.











