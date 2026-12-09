# Pruebas de carga k6: catálogo público

Este escenario simula navegación de solo lectura al catálogo público (`GET /api/productos`). No inicia sesión, no crea pedidos ni modifica inventario. Cada nivel genera una evidencia JSON en `performance/results/`; la transcripción de PowerShell conserva el resumen completo que k6 imprime en la terminal.

## Requisitos

- La VM, Docker Compose y el túnel ngrok deben estar activos y sanos.
- Ejecutar k6 desde una computadora distinta de la VM para no consumir sus recursos de generación de carga.
- Usar la URL HTTPS vigente de ngrok que apunta al frontend de la VM. No uses `TU-URL-REAL-DE-NGROK` literalmente.
- Ejecutar únicamente contra un sistema que administras y tienes autorización para probar.

El script limita el destino a hostnames HTTPS de ngrok y requiere `K6_AUTHORIZED_TARGET=YES`. Acepta solo `K6_VUS=50` o `K6_VUS=300`.

## Preparación en PowerShell

Desde la raíz del repositorio:

```powershell
New-Item -ItemType Directory -Force .\performance\results | Out-Null
$env:BASE_URL = "https://feast-vitally-clock.ngrok-free.dev"
$env:K6_AUTHORIZED_TARGET = "YES"
```

Reemplaza `TU-HOST-NGROK-VIGENTE` con el hostname real mostrado por ngrok, por ejemplo `https://nombre-asignado.ngrok-free.dev`. No pegues tokens ni secretos en el script o en Git.

## Primero: etapa de 50 usuarios virtuales

```powershell
$env:K6_VUS = "50"
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
Start-Transcript -Path ".\performance\results\catalog-50-$stamp.txt"
k6 run .\performance\k6\catalog-load.js
$result = $LASTEXITCODE
Stop-Transcript
if ($result -ne 0) { throw "k6 finalizó con error: $result" }
```

El perfil sube gradualmente a 50 VUs, los mantiene durante 2 minutos y reduce la carga. No equivale a 50 solicitudes por segundo: cada usuario espera entre 4 y 7 segundos entre consultas.

Revisa el JSON y la transcripción. Si hay errores HTTP, respuestas inválidas, reinicios o saturación, detente y no ejecutes la etapa siguiente hasta investigar.

## Después: etapa de 300 usuarios virtuales

Solo si la etapa de 50 fue estable:

```powershell
$env:K6_VUS = "300"
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
Start-Transcript -Path ".\performance\results\catalog-300-$stamp.txt"
k6 run .\performance\k6\catalog-load.js
$result = $LASTEXITCODE
Stop-Transcript
if ($result -ne 0) { throw "k6 finalizó con error: $result" }
```

Este perfil tarda varios minutos en subir a 300 VUs, los mantiene 3 minutos y luego baja gradualmente. No ejecutes ambos niveles en paralelo.

## Interpretar y documentar

Por cada ejecución conserva:

- El archivo `catalog-<VUs>-<fecha>.json` generado por k6.
- La transcripción `.txt` con los contadores de comprobaciones, tasa de errores y latencias.
- Fecha/hora, hostname probado, commit desplegado y configuración/tamaño de la VM.
- En Grafana: CPU, memoria, reinicios de contenedores y métricas de la aplicación durante el intervalo.
- `http_req_duration` p95, solicitudes totales, tasa de solicitudes fallidas y porcentaje de checks correctos.

Los resultados son mediciones, no una certificación automática de capacidad. Define los límites aceptables de latencia y errores para el proyecto antes de declarar que una etapa “aprobó”. ngrok forma parte del recorrido y puede afectar las mediciones; registra que la prueba pasó por el túnel.

## Errores comunes

- `lookup ... no such host`: se dejó el texto de ejemplo, el hostname de ngrok cambió o el túnel está apagado.
- `BASE_URL must be ...`: el valor debe ser una URL HTTPS sin `/api` ni rutas al final.
- El script rechaza el host: el escenario está restringido a hostnames ngrok; no apuntes a dominios ajenos.
- El JSON no aparece: crea `performance/results` antes de correr k6.

## Flujo sintético de registro y compra (solo staging aislado)

El escenario `k6/ecommerce-flow.js` registra una cuenta de cliente sintética por VU, inicia sesión, consulta el catálogo, crea un checkout y luego alterna lecturas del catálogo y los pedidos propios. Cada VU registra como máximo una cuenta y crea como máximo una compra. Se limita a una validación de 1 VU o niveles de 50, 100, 250 y 500 VUs por ejecución.

**No lo ejecutes contra producción ni contra la base actual de la tienda.** El checkout crea pedidos persistentes, descuenta inventario y publica eventos para los otros servicios. No hay pago externo en el escenario, pero sí son escrituras reales en el staging. Usa una VM/BD aislada, datos sintéticos, respaldo o snapshot restaurable y ningún usuario real.

Antes de probar:

1. Prepara staging con el mismo commit/configuración de servicios que quieres evaluar y comprueba que login, catálogo y una compra manual sintética funcionan.
2. Selecciona un producto activo y una presentación existente en el catálogo de staging.
3. Garantiza stock para el nivel del ensayo. Los pedidos usan una unidad del mismo producto/presentación: para 500 VUs necesitas al menos 500 unidades disponibles al empezar esa corrida.
4. Usa un `K6_RUN_ID` nuevo de cinco dígitos por ejecución. Se usa para crear DNI, correo y usuario únicos; no reutilices un ID ni borres usuarios de la base productiva.
5. Guarda evidencia y restaura el snapshot/reinicia los datos de staging antes de otra corrida transaccional. El test no limpia cuentas, pedidos, eventos ni movimientos de inventario.

Ejemplo PowerShell desde la raíz del repositorio. Reemplaza el hostname por la URL HTTPS activa de **tu staging**, el ID de producto y el ID de presentación del catálogo de staging:

```powershell
New-Item -ItemType Directory -Force .\performance\results | Out-Null
$env:BASE_URL = "https://feast-vitally-clock.ngrok-free.dev"
$env:K6_STAGING_CONFIRMED = "YES"
$env:K6_RUN_ID = "82417"
$env:TEST_PRODUCT_ID = "1"
$env:TEST_PRESENTATION_ID = "1"
$env:K6_MAX_VUS = "1"

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
Start-Transcript -Path ".\performance\results\ecommerce-1-$stamp.txt"
k6 run .\performance\k6\ecommerce-flow.js
$result = $LASTEXITCODE
Stop-Transcript
if ($result -ne 0) { throw "k6 finalizó con error: $result" }
```

Revisa el resumen JSON y la transcripción antes de avanzar. Si el registro, login, consulta del producto o checkout falla, detén la prueba y revisa logs de Auth, Gateway, Sales, Inventory y RabbitMQ en staging. No continúes a un nivel mayor por defecto.

Solo después de que la validación de 1 VU funcione, restaura el snapshot/refresca el inventario de staging, usa un `K6_RUN_ID` nuevo y comienza con 50 VUs. Revisa esa evidencia antes de pasar a 100, 250 y finalmente 500, cada nivel en una corrida separada. El perfil de 500 aumenta por etapas, mantiene 500 VUs durante 3 minutos y luego reduce la carga.

El resumen incluye contadores de cuentas, logins, pedidos y fallos del flujo, además de latencias agregadas y resultados de checks. Si el registro crea menos cuentas que VUs, algunos VUs no llegarán al checkout; evalúa cada paso por separado y no interpretes esa corrida como 500 compras completadas.
