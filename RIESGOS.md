# Riesgos técnicos del corte de apertura (versión 2)

Riesgos de lo que construí (API `GET`/`POST /api/v1/cdts` y pantalla Mis CDT), no del incidente de la v1 (ver INCIDENTE.md).

**Escalas.** Probabilidad: Baja / Media / Alta / Cierta. Impacto: Bajo / Medio / Alto / Crítico. Afecta dinero, norma o seguridad → Alto o Crítico.

## Resumen priorizado

| # | Riesgo | Prob. | Impacto | Prioridad |
|---|---|---|---|---|
| R1 | Doble apertura por reintento o doble envío | Media | Alto | 🔴 Antes de producción |
| R2 | Débito solo en la base propia, sin integración real con el core | Cierta | Crítico | 🔴 Antes de producción |
| R3 | Tasas cargadas al arrancar: quedan viejas cuando Tesorería cambia | Alta | Alto | 🔴 Antes de producción |
| R4 | Festivos configurados solo hasta 2028 | Cierta | Alto | 🟠 Fecha conocida |
| R5 | Suplantación si el servicio se expone sin la puerta de enlace | Baja | Crítico | 🟠 Despliegue |
| R6 | Datos semilla de prueba aplicados en producción | Media | Alto | 🟠 Despliegue |
| R7 | Diferencia de un peso entre la vista previa y la liquidación | Baja | Alto | 🟡 Monitorear |
| R8 | Confirmación cerca de medianoche: cambia la fecha de apertura | Baja | Medio | 🟡 Monitorear |
| R9 | Rendimiento medido solo en un equipo local | Media | Medio | 🟡 Antes de producción |
| R10 | Accesibilidad verificada sin contraste ni navegadores reales | Media | Medio | 🟡 Antes de producción |
| R11 | Fuga de datos sensibles en registros de error | Baja | Alto | 🟡 Monitorear |

## Detalle

### R1 Doble apertura por reintento o doble envío
- **Escenario:** el cliente confirma, la red se corta después de que el servidor debitó, y el cliente vuelve a confirmar; o un proxy reintenta el `POST`. Se abren dos CDT y se debita dos veces. Es el mismo patrón del incidente de la v1, ahora en la apertura.
- **Probabilidad:** Media (móviles, redes inestables, impaciencia del usuario). **Impacto:** Alto (débito duplicado al cliente).
- **Mitigación actual:** el botón se desactiva mientras se envía; ante un fallo de red el cliente **no** reintenta solo y recarga la lista para que el usuario vea si el CDT se abrió (D-22).
- **Mitigación pendiente:** cabecera `Idempotency-Key`, que el cliente genera una vez por confirmación. El servidor la guarda con un índice único junto con la respuesta, en la misma transacción del débito, y ante una repetición devuelve la misma respuesta.
- **Verificación:** prueba de integración con dos `POST` concurrentes con la misma clave → un solo CDT, un solo débito y dos respuestas 201 idénticas.

### R2 Débito solo en la base propia, sin integración real con el core
- **Escenario:** el corte debita `cuenta.saldo_disponible` en PostgreSQL, pero el saldo real vive en el core. En producción, el débito en el core puede fallar o quedar "desconocido" (timeout), igual que en el incidente.
- **Probabilidad:** Cierta (es una simplificación del corte). **Impacto:** Crítico (CDT abierto sin dinero, o dinero debitado sin CDT).
- **Mitigación:** débito en el core con `Idempotency-Key` estable por apertura. Estados `APERTURA_EN_CURSO` → `ACTIVO` / `RECHAZADO`, registrados con outbox. Un timeout deja la apertura en curso, no la marca fallida, y se reconcilia antes de reintentar. Limitador de ritmo hacia la cuota del core.
- **Verificación:** pruebas de contrato contra un simulador del core (cola, timeout y deduplicación), con caos: el core responde tarde → 0 débitos duplicados y 0 CDT sin débito.

### R3 Tasas cargadas al arrancar
- **Escenario:** Tesorería cambia la tasa varias veces al día, pero la oferta se lee de `application.yml` al arrancar. Hasta el próximo despliegue se ofrecen tasas viejas.
- **Probabilidad:** Alta. **Impacto:** Alto (tasas fuera de norma; si la vigente subió, el cliente recibe menos de lo que el banco ofrece).
- **Mitigación actual:** el cliente nunca tiene tasas propias: todo viene del GET (D-07). `TASA_ACTUALIZADA` protege al cliente si la tasa bajó.
- **Mitigación pendiente:** tabla de tesorería (o evento de Tesorería) detrás del mismo `ParametrosTesoreriaPort`, con caché de pocos segundos. `publicadaEn` pasa a ser el instante real de publicación.
- **Verificación:** prueba de integración que cambia la tasa en la fuente sin reiniciar → el siguiente GET la muestra, y un `POST` con la tasa vieja más alta recibe 409.

### R4 Festivos configurados solo hasta 2028
- **Escenario:** `CalendarioHabil` falla a propósito si una fecha cae en un año sin festivos (supuesto S-07). Desde enero de 2028, el vencimiento del plazo de 360 días cae en 2029, y **el GET entero falla** (calcula los tres plazos), además de la apertura.
- **Probabilidad:** Cierta (tiene fecha). **Impacto:** Alto (pantalla caída).
- **Mitigación:** cargar los festivos al menos 2 años hacia adelante, con una tarea anual de Tesorería. Validación al arrancar que **impide iniciar** si la cobertura es menor que el plazo máximo más un año, y una alerta 6 meses antes.
- **Verificación:** prueba unitaria con un reloj fijo en 2028-06-01 que exige un error claro de configuración al arrancar, en lugar de un 500 al consultar.

### R5 Suplantación si el servicio se expone sin la puerta de enlace
- **Escenario:** el servicio confía en `X-Cliente-Id` (D-13). Si alguien llega al servicio sin pasar por la puerta de enlace, puede consultar y abrir CDT de otro cliente con solo cambiar la cabecera.
- **Probabilidad:** Baja (depende del despliegue). **Impacto:** Crítico.
- **Mitigación:** red privada sin entrada pública al servicio, mTLS o firma entre la puerta de enlace y el servicio, y la puerta de enlace sobrescribe (nunca reenvía) la cabecera que manda el cliente.
- **Verificación:** prueba de red desde fuera del perímetro (conexión rechazada) y prueba de la puerta de enlace: una petición con un `X-Cliente-Id` falso termina con el identificador del token.

### R6 Datos semilla de prueba aplicados en producción
- **Escenario:** `V2__datos_iniciales.sql` es una migración de Flyway como cualquier otra: se aplicaría en producción y crearía cuentas y CDT ficticios.
- **Probabilidad:** Media. **Impacto:** Alto (datos falsos en un sistema financiero).
- **Mitigación:** mover la semilla a `db/seed`, que solo se incluye con un perfil `local`/`test` (`spring.flyway.locations` por perfil).
- **Verificación:** prueba de arranque con el perfil `prod` contra una base vacía: debe quedar sin filas en `cuenta` ni en `cdt`.

### R7 Diferencia de un peso entre la vista previa y la liquidación
- **Escenario:** el cliente calcula la vista previa con `Math.pow` del navegador y el servidor con `StrictMath.pow`. Si un motor de JavaScript redondea distinto en el último bit, un caso límite (x,5) puede diferir en un peso y violar la norma "peso a peso".
- **Probabilidad:** Baja (los motores modernos son exactos o casi exactos, y los tres ejemplos del enunciado coinciden). **Impacto:** Alto (norma).
- **Mitigación actual:** la misma fórmula y el mismo orden de operaciones, retención en aritmética entera y pruebas con los ejemplos en ambos lados (D-06).
- **Mitigación posible:** que el 201 incluya la liquidación (ya lo hace) y que el cliente la compare con la vista previa; ante una diferencia, registrar la métrica. Si apareciera, cambiar a una simulación calculada por el servidor.
- **Verificación:** archivo dorado con 10.000 casos aleatorios generados por Java, contra el que corre la prueba de JS en Chrome, Firefox y Edge.

### R8 Confirmación cerca de medianoche
- **Escenario:** el cliente revisa a las 23:59 (vencimiento y días reales calculados para "hoy") y confirma a las 00:00. El servidor liquida con la fecha nueva, y el vencimiento o el neto pueden no coincidir con lo que el cliente aceptó.
- **Probabilidad:** Baja. **Impacto:** Medio.
- **Mitigación:** que el `POST` incluya la fecha de vencimiento vista y que el servidor responda 409 (como con la tasa) si cambió, para pedir una nueva confirmación.
- **Verificación:** prueba con un reloj fijo que cruza la medianoche entre el GET y el POST.

### R9 Rendimiento medido solo en un equipo local
- **Escenario:** el p95 de 104 ms (D-18) se midió con k6, la API y PostgreSQL en la misma máquina, sin red, sin la puerta de enlace y con pocos datos. El POST no se midió.
- **Probabilidad:** Media. **Impacto:** Medio (incumplir p95 ≤ 150 ms / ≤ 300 ms).
- **Mitigación:** índices por `cliente_id` (ya existen), el GET no consulta el core, y pool de R2DBC dimensionado. Medir en preproducción.
- **Verificación:** k6 en preproducción con 50 VUs sobre GET y POST (con cuentas aisladas por VU), y volumen realista de CDT por cliente.

### R10 Accesibilidad verificada sin contraste ni navegadores reales
- **Escenario:** axe-core corre en jsdom, que no calcula estilos: el contraste no se verificó automáticamente, y no hubo pruebas en Firefox, Edge ni con lectores de pantalla reales.
- **Probabilidad:** Media. **Impacto:** Medio (incumplir WCAG 2.2 AA).
- **Mitigación:** colores elegidos con contraste ≥ 4.5:1 (D-23). Agregar Playwright con `@axe-core/playwright` en Chrome, Firefox y WebKit, a 360 px y a 1280 px.
- **Verificación:** esa suite en CI sin violaciones, más una revisión manual con NVDA y con solo teclado.

### R11 Fuga de datos sensibles en registros de error
- **Escenario:** el manejador de errores registra `e.toString()` en los 500. Una excepción del driver puede incluir valores de parámetros SQL o del cuerpo de la petición.
- **Probabilidad:** Baja. **Impacto:** Alto (norma de datos).
- **Mitigación:** registrar solo el tipo de la excepción y un identificador de correlación; enmascarado centralizado en la configuración de logs; nunca registrar cuerpos de peticiones.
- **Verificación:** prueba que fuerza un error de base de datos y revisa que el log no contenga números de cuenta, montos ni identificadores de cliente.
