# Registro de decisiones — DS-FS-20261218-3uqw
Inicio: 2026-12-19 08:45 (-05:00) · Fin de la Parte 1: 2026-12-19 21:17 (-05:00) · Fin: 2026-12-19 21:55 (-05:00)

> La hora de fin es la del último commit de la Parte 3 (`90b7d71`, GUIA-EXTENSION.md). La hora de fin de la Parte 1 es la del último commit del backend (`406d6f8`). Esa hora corresponde a la reescritura del autor de los commits (`--reset-author`), así que es una cota superior: el código estaba terminado antes. El tiempo total supera los 120 minutos sugeridos; buena parte se fue en preparar el entorno (JDK 21, `JAVA_HOME`, Docker, conflicto con un PostgreSQL local en el puerto 5432).

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | `CLIENTE_NO_ENCONTRADO` = el cliente no tiene ninguna cuenta registrada (o no envía `X-Cliente-Id`). | El servicio no tiene tabla de clientes; la puerta de enlace ya autentica. | Agregaría una tabla/puerto de clientes y consultaría ahí. |
| S-02 | Una cuenta de otro cliente responde 404 `CUENTA_NO_ENCONTRADA`, no 403. | No revelar que la cuenta existe (enumeración). | Cambiaría el código en `AbrirCdtService` y su prueba. |
| S-03 | Si la tasa vigente es **mayor** que la enviada, se liquida con la tasa enviada (aceptada por el cliente) y no se rechaza. | `TASA_ACTUALIZADA` protege al cliente de recibir menos de lo que vio; recibir lo que aceptó no lo perjudica. | Rechazaría ante cualquier diferencia (`!=`). |
| S-04 | `registradoEn` de los CDT semilla = 10:00 hora Colombia del día de apertura. | El enunciado no da la hora. | Solo cambia el dato semilla en `V2__datos_iniciales.sql`. |
| S-05 | Los instantes se serializan en UTC con `Z`. | Requisito "Instantes en UTC"; el ejemplo con `-05:00` es el mismo instante. | Configurar Jackson con zona `America/Bogota`. |
| S-06 | Si `tesoreria.publicada-en` no se configura, la oferta se considera publicada al arrancar el servicio. | Hace falta un valor para `publicadaEn` y la configuración es la fuente de verdad. | Leerla de la fuente real de tesorería. |
| S-07 | Fuera de los años con festivos configurados, el calendario falla en vez de suponer que no hay festivos. | Un vencimiento mal calculado es dinero mal pagado; mejor fallar ruidosamente. | Cargar festivos de una fuente externa. |

## Decisiones

### D-01 Spring Boot 3.5.16 y Java 21
- **Tema:** stack
- **Contexto:** El enunciado exige Java 17+ y Spring Boot 3. Spring Initializr generó un proyecto con Boot 4.2.1.
- **Alternativas consideradas:** Boot 4 (último, pero incumple "Spring Boot 3"); Boot 3.5.x (última línea 3, soportada).
- **Decisión:** Boot 3.5.16 (última 3.5.x en Maven Central) con Java 21 LTS.
- **Por qué:** cumple la restricción explícita y usa la LTS más reciente compatible.
- **Consecuencias y trade-offs:** hubo que ajustar el `pom.xml` y los artefactos de prueba (Testcontainers 1.x).
- **Dónde se ve:** `cdt-api/pom.xml`.

### D-02 Arquitectura hexagonal (puertos y adaptadores)
- **Tema:** arquitectura
- **Contexto:** Las reglas de liquidación y validación son el núcleo; persistencia y HTTP son detalles. La Parte 3 pide una guía para que un junior extienda el corte.
- **Alternativas consideradas:** capas clásicas controller/service/repository (más simple, pero mezcla Spring con reglas); hexagonal (más archivos, dominio puro y testeable).
- **Decisión:** `domain` en Java puro, `application` con puertos de entrada/salida y servicios sin anotaciones de Spring, e `infrastructure` con adaptadores y configuración.
- **Por qué:** el dominio se prueba sin Spring ni base de datos (pruebas de milisegundos) y cada extensión tiene un lugar obvio.
- **Consecuencias y trade-offs:** más clases y cableado manual en `CdtConfig`; se compensa con pruebas rápidas y límites claros.
- **Dónde se ve:** `cdt-api/src/main/java/co/bancoceiba/cdt_api/{domain,application,infrastructure}`.

### D-03 R2DBC + `DatabaseClient` con SQL explícito
- **Tema:** datos
- **Contexto:** "Reactivo de extremo a extremo, sin llamadas bloqueantes".
- **Alternativas consideradas:** JPA/JDBC (bloqueante, descartado); repositorios Spring Data R2DBC (menos código, menos control sobre el `UPDATE` condicional); `DatabaseClient` con SQL.
- **Decisión:** `DatabaseClient` con SQL explícito en los adaptadores.
- **Por qué:** el débito necesita un `UPDATE ... WHERE ... RETURNING` exacto (D-05) y el modelo de dominio no lleva anotaciones de persistencia.
- **Consecuencias y trade-offs:** mapeo manual de filas; a cambio, control total del SQL.
- **Dónde se ve:** `infrastructure/adapter/out/persistence`.

### D-04 Flyway por JDBC solo para migrar
- **Tema:** datos
- **Contexto:** Los datos de 4.1 deben cargarse al iniciar, y Flyway no soporta R2DBC.
- **Alternativas consideradas:** `schema.sql` con el inicializador de R2DBC (sin versionado); Flyway con JDBC solo al arranque.
- **Decisión:** Flyway (`V1__esquema.sql`, `V2__datos_iniciales.sql`) usando JDBC únicamente durante el arranque; el tráfico va por R2DBC.
- **Por qué:** migraciones versionadas y reproducibles, sin bloquear peticiones.
- **Consecuencias y trade-offs:** hay dos URLs de conexión (JDBC y R2DBC) en la configuración.
- **Dónde se ve:** `application.yml`, `db/migration`.

### D-05 Débito atómico con `UPDATE` condicional
- **Tema:** diseño / datos
- **Contexto:** "Aperturas simultáneas con la misma cuenta nunca dejan saldo negativo."
- **Alternativas consideradas:** leer, validar y escribir (condición de carrera); `SELECT ... FOR UPDATE` (bloqueo explícito, más latencia); bloqueo optimista con versión (reintentos); `UPDATE ... SET saldo = saldo - :monto WHERE id = :id AND saldo >= :monto AND estado = 'ACTIVA' RETURNING *`.
- **Decisión:** `UPDATE` condicional atómico dentro de una transacción con el `INSERT` del CDT, más un `CHECK (saldo_disponible >= 0)` como red de seguridad.
- **Por qué:** una sola sentencia y sin bloqueos explícitos. Si devuelve cero filas → `SALDO_INSUFICIENTE`. La validación previa del saldo es solo para dar un buen mensaje.
- **Consecuencias y trade-offs:** la verdad está en la base, no en memoria.
- **Dónde se ve:** `CuentaR2dbcAdapter`, `AbrirCdtService`, prueba `veinteAperturasSimultaneasNuncaDejanSaldoNegativo` (20 aperturas simultáneas de 10 M sobre 120 M → exactamente 12×201, 8×422 y saldo final 0).

### D-06 Fórmula de interés idéntica a la del cliente
- **Tema:** diseño
- **Contexto:** "Lo que el cliente ve antes de confirmar coincide, peso a peso, con lo que liquida el servidor."
- **Alternativas consideradas:** `BigDecimal` con potencia fraccionaria (Java no la tiene exacta; habría que aproximar); `double` con el mismo orden de operaciones que JavaScript.
- **Decisión:** `Math.round(monto * (StrictMath.pow(1 + tasa/100, dias/365.0) - 1))`; la retención se calcula con `BigDecimal` HALF_UP sobre el interés ya redondeado.
- **Por qué:** `StrictMath` da resultados reproducibles e iguales al `Math.pow` de JS (IEEE 754). Lo verifiqué con Node contra los tres ejemplos del enunciado (221.954/15.537/10.206.417, 383.669/26.857/8.356.812 y 1.537.571/107.630/16.429.941).
- **Consecuencias y trade-offs:** el cliente debe implementar exactamente la misma fórmula; queda documentado y probado en ambos lados.
- **Dónde se ve:** `CalculadoraLiquidacion`, `CalculadoraLiquidacionTest`.

### D-07 Tasas, monto mínimo y festivos en configuración
- **Tema:** diseño / operación
- **Contexto:** "Los cambios de tasa rigen en el portal de inmediato, sin publicar una nueva versión del cliente." El incidente muestra un cliente con tabla de tasas quemada.
- **Alternativas consideradas:** constantes en el código; tabla en la base; `@ConfigurationProperties` validadas.
- **Decisión:** `tesoreria.*` en `application.yml`, validado al arrancar (`@Validated`), detrás de `ParametrosTesoreriaPort`. El GET entrega la oferta y el cliente nunca la tiene quemada.
- **Por qué:** cumple lo pedido ("en configuración") y el puerto permite cambiar la fuente sin tocar el dominio.
- **Consecuencias y trade-offs:** cambiar una tasa requiere reiniciar el servicio (o un refresco de configuración). Queda en "Si tuviera más tiempo".
- **Dónde se ve:** `TesoreriaProperties`, `TesoreriaConfigAdapter`.

### D-08 `TASA_ACTUALIZADA` (409) con la tasa vigente en la respuesta
- **Tema:** diseño
- **Contexto:** El cliente pudo ver una tasa que ya cambió.
- **Alternativas consideradas:** liquidar siempre con la tasa vigente (el cliente recibiría algo distinto de lo que aceptó); rechazar con 409 e incluir `tasaVigente`.
- **Decisión:** 409 solo si la vigente es menor que la enviada (ver S-03), con `tasaVigente` en el cuerpo para reconfirmar en un paso.
- **Dónde se ve:** `AbrirCdtService`, `TasaActualizadaException`, `ManejadorErrores`.

### D-09 Orden fijo de validaciones
- **Tema:** diseño
- **Contexto:** Varias reglas pueden fallar a la vez; el código devuelto debe ser determinista y probable.
- **Decisión:** cliente → cuenta existe y es del cliente → cuenta habilitada → plazo ofrecido → tasa → monto mínimo → saldo → débito atómico.
- **Por qué:** primero lo que revela menos (existencia y propiedad), después las reglas de negocio y al final la operación costosa.
- **Dónde se ve:** `AbrirCdtService`, `CasosDeUsoTest`.

### D-10 Calendario hábil: L–V sin festivos, ajuste al siguiente día hábil
- **Tema:** diseño
- **Contexto:** El vencimiento no puede caer en fin de semana ni festivo; el puente de enero es el escenario crítico.
- **Decisión:** vencimiento nominal = apertura + plazo, movido al siguiente día hábil; `diasReales` = días entre apertura y vencimiento ajustado, y el interés se calcula con `diasReales`.
- **Dónde se ve:** `CalendarioHabil`, `CalendarioHabilTest` (caso 2026-10-11 → 2027-01-12, 93 días).

### D-11 Validación estricta de entrada
- **Tema:** seguridad / diseño
- **Contexto:** Montos enteros en pesos y `tasaEA` con dos decimales; un monto `5000000.5` no debe truncarse en silencio.
- **Alternativas consideradas:** configuración por defecto de Jackson (convierte y trunca); configuración estricta.
- **Decisión:** `fail-on-unknown-properties`, sin coerción de flotante a entero ni de escalares, y Bean Validation (`@Positive`, `@Digits(3,2)`). Los errores vuelven como 400 `VALIDACION` con el campo y un código (`REQUERIDO`, `DEBE_SER_POSITIVO`, `MAXIMO_DOS_DECIMALES`, `TIPO_INVALIDO`, `NO_PERMITIDO`).
- **Dónde se ve:** `application.yml`, `AperturaRequest`, `ManejadorErrores`.

### D-12 Número de cuenta enmascarado y sin datos sensibles en logs
- **Tema:** seguridad
- **Contexto:** "El número completo de la cuenta no llega al navegador ni a los registros."
- **Decisión:** las respuestas solo llevan `••••NNNN`; `Cuenta.toString()` también enmascara; los errores 500 se registran con `e.toString()` sin cuerpo; no se exponen stacktraces; `Cache-Control: no-store` en `/api/**`.
- **Dónde se ve:** `Cuenta`, `ManejadorErrores`, `SinCacheWebFilter`, `application.yml`.

### D-13 Identidad por `X-Cliente-Id`, sin autenticación propia
- **Tema:** seguridad
- **Contexto:** "La puerta de enlace autentica y propaga `X-Cliente-Id`; el servicio no recibe tokens."
- **Decisión:** el servicio confía en la cabecera, y si falta o viene vacía responde 404 `CLIENTE_NO_ENCONTRADO`. No agregué Spring Security.
- **Consecuencias y trade-offs:** el servicio no debe exponerse fuera de la puerta de enlace (riesgo documentado).

### D-14 Reloj inyectado (`Clock`) en zona `America/Bogota`
- **Tema:** diseño / pruebas
- **Contexto:** "Apertura hoy" depende de la fecha de Colombia, no de la del servidor.
- **Decisión:** bean `Clock` con zona `America/Bogota`; las pruebas lo reemplazan por uno fijo (2027-03-01) con `@Primary`.
- **Dónde se ve:** `CdtConfig`, `CdtApiIntegracionTest`.

### D-15 Pruebas: dominio y casos de uso sin Spring; integración con Testcontainers
- **Tema:** pruebas
- **Contexto:** "Cada regla y código de error lleva su prueba", ejecutables con un solo comando.
- **Alternativas consideradas:** H2 en memoria (dialecto distinto, no prueba el `UPDATE ... RETURNING` ni los `CHECK`); PostgreSQL real con Testcontainers.
- **Decisión:** unitarias de dominio, casos de uso con dobles en memoria (`Fakes`), e integración HTTP con `WebTestClient` sobre PostgreSQL 16 real. Total: 55 pruebas con `./mvnw test`.
- **Consecuencias y trade-offs:** las de integración necesitan Docker en marcha.
- **Dónde se ve:** `cdt-api/src/test`.

### D-16 PostgreSQL 16 en Docker Compose, publicado en el puerto 5433
- **Tema:** operación
- **Contexto:** "Base de datos relacional que se levante con un comando." En el equipo de desarrollo había un PostgreSQL de Windows ocupando el 5432, que respondía en lugar del contenedor (error de autenticación).
- **Decisión:** `compose.yaml` con `postgres:16-alpine` publicado en `5433:5432`, y `spring-boot-docker-compose` lo levanta al ejecutar la app.
- **Dónde se ve:** `cdt-api/compose.yaml`, `application.yml`.

### D-18 Medición de rendimiento con k6 sobre el GET
- **Tema:** rendimiento / pruebas
- **Contexto:** Sección 7: medir el endpoint más exigido. Requisito: con 50 usuarios concurrentes, GET con p95 ≤ 150 ms. El GET es el más exigido: lo consultan todos los clientes, y el incidente muestra que se sondeaba cada 10 s.
- **Alternativas consideradas:** JMeter (pesado, con configuración en XML); Gatling (bueno, pero agrega un build de Scala/Java); `ab`/`hey` (sin umbrales declarativos); k6 (script corto en JS con umbrales que hacen fallar la corrida).
- **Decisión:** k6 con 50 VUs constantes durante 30 s, umbrales `p(95)<=150` y menos de 1 % de errores, y un check de contenido además del código de estado.
- **Resultado:** p95 = 104 ms, p99 = 158 ms, 715 req/s, 0 % de errores (equipo local, JVM caliente). En frío, la primera corrida dio p95 = 133 ms.
- **Consecuencias y trade-offs:** la medición es en un solo equipo, con k6, la API y PostgreSQL compitiendo por la CPU; no reemplaza una prueba en un entorno productivo. No medí el POST, porque cada apertura consume saldo real y requiere preparar datos aislados.
- **Dónde se ve:** `perf/get-cdts.js`, README.

### D-19 La oferta publica el porcentaje de retención
- **Tema:** diseño
- **Contexto:** Antes de enviar, el formulario debe mostrar intereses, retención y neto, y todo tiene que coincidir peso a peso con el servidor. El contrato 4.2 no incluía el porcentaje de retención.
- **Alternativas consideradas:** quemar el 7 % en el cliente (es el error del incidente: tablas de negocio en el navegador); un tercer endpoint de simulación (el enunciado pide dos, y suma un viaje de red por cada cambio en el formulario); agregar `porcentajeRetencion` a `oferta`.
- **Decisión:** campo aditivo `oferta.porcentajeRetencion` en el GET. Es compatible hacia atrás.
- **Por qué:** el servidor sigue siendo la única fuente de verdad de las reglas, y el cliente calcula sin red con los mismos datos.
- **Dónde se ve:** `ConsultaResponse`, `ConsultarCdtsService`, `cdt-web/src/app/cdts/dominio/liquidacion.ts`.

### D-20 Angular 22 standalone, signals y zoneless, organizado por funcionalidad
- **Tema:** stack / arquitectura
- **Contexto:** El enunciado pide Angular 17+. La pantalla es pequeña y privada.
- **Alternativas consideradas:** NgModules y Zone.js (enfoque anterior); standalone con signals y detección de cambios sin Zone.js (es el valor por defecto en Angular 22).
- **Decisión:** componentes standalone, estado en signals, formularios reactivos (estables; los Signal Forms todavía son experimentales) y sin SSR (no aporta en una pantalla privada). Las carpetas se organizan por funcionalidad (`cdts/`), con `data` (HTTP y contrato), `dominio` (liquidación pura), `ui` (formato y mensajes) y los componentes.
- **Consecuencias y trade-offs:** `MisCdts` es el contenedor que carga y refresca los datos; `AbrirCdt` maneja su propio envío porque necesita mapear los errores del servidor a sus campos.
- **Dónde se ve:** `cdt-web/src/app/cdts`.

### D-21 Validación coherente en ambas capas
- **Tema:** diseño
- **Contexto:** "Valida las mismas reglas que el servidor y muestra junto a cada campo los errores del servidor."
- **Decisión:** el cliente valida cuenta obligatoria y habilitada, monto entero positivo (texto con `inputmode="numeric"`, sin puntos ni decimales, para no truncar como lo hace `type=number`), mínimo de la oferta, saldo de la cuenta elegida y plazo ofrecido. Los errores del servidor llegan con el mismo nombre de campo (`cuentaId`, `monto`, `plazoDias`) y se muestran junto al campo. Se guardan aparte de los validadores, porque Angular revalida al volver a renderizar y los borraría, y se limpian cuando el usuario edita el campo.
- **Por qué:** el cliente da respuesta inmediata y el servidor sigue siendo la autoridad (saldo real, tasa vigente).
- **Dónde se ve:** `abrir-cdt.ts`, `ui/mensajes.ts`, `abrir-cdt.spec.ts`.

### D-22 Confirmación explícita en dos pasos y manejo de `TASA_ACTUALIZADA`
- **Tema:** diseño
- **Contexto:** "Solo envía con la confirmación explícita del cliente." El incidente muestra reintentos que duplicaron operaciones.
- **Alternativas consideradas:** casilla "Acepto" en el mismo formulario (fácil de marcar sin leer); un paso de revisión con un botón "Confirmar y abrir CDT".
- **Decisión:** "Revisar condiciones" muestra la liquidación completa y solo el botón de confirmación envía. El botón se desactiva mientras se envía, para evitar el doble envío. Con 409 se recalcula con `tasaVigente` y se pide una nueva confirmación, sin reintentar solo. Si falla la red, no se reintenta: se recargan los datos para que el cliente vea si el CDT quedó abierto.
- **Consecuencias y trade-offs:** sin `Idempotency-Key` en el servidor, un reintento manual después de un corte de red todavía podría duplicar; queda documentado.
- **Dónde se ve:** `abrir-cdt.ts`, `abrir-cdt.spec.ts`.

### D-23 Accesibilidad WCAG 2.2 AA y revisión automática con axe-core
- **Tema:** diseño / pruebas
- **Contexto:** WCAG 2.2 AA, Chrome/Edge/Firefox, desde 360 px, y una revisión automática de accesibilidad.
- **Decisión:**
  - Estructura y semántica: `lang="es-CO"`, etiquetas en todos los campos, `fieldset`/`legend` para el plazo, y tablas con `caption` y encabezados.
  - Errores: `aria-invalid` y `aria-describedby` hacia el error y la ayuda.
  - Anuncios y foco: el foco pasa al primer error o al resumen, y los anuncios usan `role="status"`/`alert`.
  - Lectura de cuentas: los números enmascarados se leen "terminada en 4821" (texto oculto, con los puntos marcados `aria-hidden`).
  - Visual: foco visible de 3 px, controles de al menos 44 px de alto (supera el mínimo de 24 px de WCAG 2.2) y colores con contraste AA.
  - 360 px: las tablas se desplazan horizontalmente dentro de una región que se puede enfocar con el teclado.
  - Revisión automática: axe-core en las pruebas de componentes (etiquetas `wcag2a`/`wcag2aa`/`wcag21aa`/`wcag22aa`), en el formulario vacío, con errores, en la confirmación y en la pantalla con datos.
- **Alternativas consideradas:** Lighthouse o Playwright con `@axe-core/playwright` sobre el navegador real (detecta contraste, pero suma navegadores y un servidor a la cadena de pruebas); axe-core en jsdom dentro de `ng test` (rápido y en el mismo comando, pero jsdom no calcula estilos).
- **Consecuencias y trade-offs:** la regla de contraste no se puede evaluar en jsdom; los colores se eligieron con relaciones ≥ 4.5:1 y queda pendiente verificarlos con axe en el navegador real.
- **Dónde se ve:** `testing/accesibilidad.ts`, `*.spec.ts`, `styles.scss`.

### D-24 Datos sensibles en el cliente
- **Tema:** seguridad
- **Contexto:** "El número completo de la cuenta no llega al navegador ni a los registros, y nada del cliente se guarda en el almacenamiento del navegador."
- **Decisión:** el cliente solo recibe números enmascarados; no usa `localStorage`, `sessionStorage` ni cookies; el `X-Cliente-Id` simulado lo agrega un interceptor solo a `/api/` y vive en memoria; el servidor responde con `Cache-Control: no-store`; no se escriben datos del cliente en `console`.
- **Dónde se ve:** `sesion.interceptor.ts`, `SinCacheWebFilter`.

### D-25 Proxy de desarrollo en vez de CORS
- **Tema:** operación
- **Decisión:** `proxy.conf.json` reenvía `/api` a `localhost:8080`, así el cliente y la API comparten origen y no hace falta abrir CORS en el servidor.
- **Por qué:** en producción, la puerta de enlace sirve ambos bajo el mismo dominio; abrir CORS solo para desarrollo agrandaría la superficie sin necesidad.

### D-17 Lo que decidí no hacer en el backend
- **Tema:** proceso
- **Decisión:** no implementé idempotencia de la apertura (`Idempotency-Key`), caché de la consulta, OpenAPI ni la contenerización de la app.
- **Por qué:** fuera del alcance de los dos endpoints en el tiempo disponible. La idempotencia es la mitigación clave del incidente y queda en RIESGOS.md / "Si tuviera más tiempo".

## Lo que dejé fuera y por qué
- **Idempotencia en `POST /api/v1/cdts`:** un doble clic o un reintento puede abrir dos CDT. Requiere una tabla de claves y una cabecera; quedó priorizada para después.
- **Refresco de tasas sin reinicio:** hoy la oferta se carga al arrancar.

## Si tuviera más tiempo
- `Idempotency-Key` en la apertura con una tabla de respuestas guardadas.
- Fuente de tasas recargable (tabla o servicio de tesorería) con caché de corta duración.
- Contrato OpenAPI generado y pruebas de contrato entre cliente y servidor.
- Métricas (Micrometer) de latencia por endpoint y de códigos de negocio.
- Revisión de accesibilidad en el navegador real (Playwright + `@axe-core/playwright`) para incluir el contraste, y pruebas en Firefox y Edge.
- Medición del POST con datos aislados por usuario virtual.
