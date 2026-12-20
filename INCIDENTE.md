# Incidente del 17 de noviembre de 2026 — Pago de vencimientos de CDT (versión 1)

> Las referencias `Lnn` apuntan a las líneas del registro del incidente (sección 4.1 del enunciado). Hora de Colombia.

## Resumen

El martes 17 de noviembre, primer día hábil después del puente festivo (sábado 14, domingo 15 y lunes 16), vencían **7.912 CDT**, 4,2 veces la media de un día hábil (1.880, L26). El liquidador los abonó en el core con 256 llamadas concurrentes contra una cuota de 60 tps compartida con todo el canal digital. El core encoló las llamadas, y el liquidador las dio por fallidas a los 2 s y las reintentó de inmediato **con una referencia nueva y sin `Idempotency-Key`**. Como el core procesa todo lo encolado aunque nadie espere la respuesta, cada intento abandonado terminó siendo **un abono más**.

Resultado:
- **1.941 CDT pagados más de una vez** (133 de ellos, tres veces).
- **47.318 millones de pesos abonados de más** (L25).
- 57 % de errores 504 en "Mis CDT" (L17).
- 22 % de rechazos en transferencias y pagos de otros productos (L21).
- 1.260 llamadas al centro de contacto (L27).

**Causa raíz:** en el **servidor**, en la integración del `LiquidadorVencimientos` con el core. El liquidador hace reintentos no idempotentes: genera una referencia por intento (`CDT-<id>-<intento>`), no envía `Idempotency-Key` y trata un timeout (resultado desconocido) como un fallo (resultado conocido). Además, no limita su ritmo a la cuota del core.

El cliente web 2.3 **amplificó** el incidente, pero no lo causó. Por separado, tiene un **defecto propio** de cálculo (L28–L29).

## Cronología

| Hora | Línea | Hecho | Lectura |
|---|---|---|---|
| 06:00:00 | L01 | Arranca el liquidador con 7.912 CDT | Volumen acumulado de 4 días (puente); la media es 1.880 (L26). |
| 06:00:00 | L02 | Se encolan 7.912 SMS: «el abono estará en tu cuenta en la mañana» | Promesa al cliente antes de pagar. Lleva a muchos clientes a abrir el portal (L10). |
| 06:00:02 | L03 | Core: 60 de 60 tps, 1.140 en cola | La cuota se satura en 2 s: 256 llamadas concurrentes contra 60 tps. |
| 06:00:04 | L04 | Timeout de `CDT-81273-1`; reintento con `CDT-81273-2` | **Mecanismo del daño**: el primer intento sigue en la cola del core, y el segundo es otra operación distinta para el core. |
| 06:00:09 | L05 | 3.840 en cola; espera media 14 s | La espera supera 7 veces el timeout de 2 s: casi todo intento "falla" y aun así se ejecuta después. |
| 06:00:30 | L06 | 2.870 reintentos en 30 s; 3 de cada 4 abonos en timeout | Reintentos sin espera: más carga sobre un recurso ya saturado (realimentación positiva). |
| 06:01:00 | L07 | CPU de cdt-api 22 %, PostgreSQL 18 %, consulta media 3 ms | Los recursos propios están ociosos: el cuello de botella es externo. |
| 06:05:00 | L08 | 9.480 abonos `CDT-` aplicados | **Primera evidencia de duplicados**: más abonos aplicados (9.480) que CDT existentes (7.912). |
| 06:10:00 | L09 | 5.698 PAGADO y 2.214 ERROR_LIQUIDACION | Buena parte de los "ERROR" ya estaban pagados (o seguían en cola) en el core. |
| 06:12:30 | L10 | 1.420 sesiones con Mis CDT abierta, GET cada 10 s | Sondeo del cliente 2.3, provocado por el SMS. |
| 06:12:41 | L11 | GET: la consulta de saldo al core no responde en 3 s | El GET de la v1 consume la **misma cuota** del core que los abonos. |
| 06:12:41 | L12 | 38 % de 504 en el GET | |
| 06:12:42 | L13 | El cliente reintenta de inmediato (1 de 5) | Reintentos sin espera también en el cliente: multiplican la carga hasta ×6. |
| 06:15:00 | L14 | 9.800 GET/min (lo normal es 700) | ×14 de tráfico; cada GET pide saldos al core. |
| 06:20:00 | L15 | Réplicas de cdt-api de 3 a 6 | Acción de contención equivocada (ver hipótesis descartadas). |
| 06:22:10 | L16 | 11.300 en cola; espera 41 s; 60 tps | El core procesa a su ritmo constante: no está caído, está saturado. |
| 06:24:00 | L17 | 57 % de 504 en el GET | Empeora después de escalar. |
| 06:30:00 | L18–L19 | Reproceso de los 2.214 "ERROR" con referencias `-5`, `-6`… | **Segunda ola de duplicados**: se repagan CDT cuyos intentos anteriores ya se aplicaron o se aplicarán. |
| 06:50:00 | L20 | Timeout de 2 s a 10 s y reintentos de 3 a 5 | Cambio en caliente que agrega hasta 2 intentos más por CDT, cada uno con referencia nueva. |
| 07:05:00 | L21 | 16.900 en cola; transferencias y pagos con 22 % de rechazos | El incidente se extiende a otros productos del canal digital. |
| 07:40:00 | L22 | 7.912 PAGADO | El sistema "termina bien" según su propio estado, pero el core no coincide. |
| 08:10:00 | L23 | GET p95 210 ms y 0,3 % de 504 | Se normaliza cuando baja la cola. |
| 08:30:00 | L24 | La prueba de carga del proveedor usó 2.500 vencimientos | No cubrió el pico de un puente ni la cuota compartida. |
| 09:00:00 | L25 | Conciliación: 1.941 CDT duplicados, 47.318 millones de más | Impacto financiero confirmado. |
| 09:30:00 | L27 | 1.260 llamadas: "sigue en liquidación" y "me llegó dos veces" | Impacto en clientes. |
| 10:00:00 | L28–L29 | 96 quejas: el portal mostró un neto mayor que el abonado. El cliente 2.3 calcula con `tasaEA × plazo / 365` y una tabla de tasas en su código | **Defecto independiente**, en el cliente. |
| 11:00:00 | L30 | Enero: puente del 9 al 11; se estiman 8.300 vencimientos el martes 12 | Más volumen que el 17 de noviembre: si no se corrige, se repite y es peor. |

## Hipótesis descartadas

| Hipótesis | Por qué se descarta | Evidencia |
|---|---|---|
| Falta de CPU, memoria o base de datos en cdt-api | CPU 22 %, memoria 48 %, PostgreSQL 18 % y consultas de 3 ms en plena falla. | L07 |
| Pocas réplicas de cdt-api | Al pasar de 3 a 6 réplicas la cola subió a 11.300 y los 504 al 57 %. El liquidador corre en una sola réplica (bloqueo distribuido), y más réplicas solo sirven más GET que también van al core. | L15, L16, L17, L01 |
| Falla o caída del core | El core procesó a 60 tps de forma constante y aplicó todo lo que recibió: se comportó según su contrato (encolar y procesar lo encolado). | L03, L08, L16 |
| Timeout demasiado corto como causa | Subirlo a 10 s no detuvo los duplicados: el abono sigue sin ser idempotente, la cola ya pasaba de 41 s y además se agregaron reintentos. Un timeout más largo solo reduce cuántos intentos se abandonan. | L16, L20, L21 |
| Doble ejecución del liquidador (falla del bloqueo distribuido) | Cada corrida aparece en una sola réplica (`cdt-api-2` a las 06:00, `cdt-api-5` a las 06:30); los duplicados se explican por referencias distintas dentro de una misma corrida. | L01, L04, L18, L19 |
| Volumen anormal imposible de prever | El volumen es consecuencia directa de un puente festivo conocido, y el máximo normal (2.310) ya superaba la prueba del proveedor (2.500 es apenas un 8 % más). Es un hueco en la verificación, no la causa. | L24, L26, L30 |
| El cliente web causó los duplicados | El cliente solo hace GET de consulta; los abonos los ejecuta el liquidador en el servidor. El cliente amplificó la carga sobre el core, pero no creó abonos. | L10–L14, L08 |

## Causa raíz

**Capa: servidor, en la integración de cdt-api con el core (`LiquidadorVencimientos`).**

Abonar es una operación **no segura de repetir**, y el liquidador la repitió como si lo fuera:

1. **Referencia distinta por intento.** `CDT-<id>-<número de intento>` hace que el core vea cada reintento como un abono nuevo (L04, L19).
2. **Sin `Idempotency-Key`.** El core ofrece deduplicar con esa cabecera; no se usó.
3. **Un timeout se trató como un fallo.** El resultado de una llamada que vence por timeout es **desconocido**: el core la tiene en cola y la va a procesar. Marcarla `ERROR_LIQUIDACION` y reprocesarla a los 30 minutos garantiza un segundo pago (L09, L18).

**Condición que lo detonó:** el liquidador no respeta la capacidad del core. Lanza 256 llamadas concurrentes contra una cuota de 60 tps **compartida** con transferencias, pagos y consultas, sin espera entre reintentos (L03, L05, L06). Con ese ritmo, la espera en cola (14 s a 41 s) siempre supera el timeout (2 s), así que casi todos los intentos se abandonan y se repiten.

Para dimensionarlo: 7.912 abonos a 20 tps tardan **6,6 minutos**. No hacía falta más capacidad; hacía falta no inundar el core.

### Factores contribuyentes

- **El GET de la v1 consulta saldos en el core** en cada petición (L11) y compite por la misma cuota que los abonos.
- **Cliente 2.3**: sondeo cada 10 s y 5 reintentos inmediatos ante error (L10, L13), que llevaron el GET de 700 a 9.800 por minuto (L14).
- **SMS a las 06:00** que promete el abono "en la mañana", antes de que exista el pago (L02), y dispara las visitas al portal y las llamadas (L27).
- **Cambio en caliente sin análisis** (L20): más reintentos sobre una operación no idempotente.
- **Prueba de carga insuficiente** (L24): 2.500 vencimientos, sin puente festivo, sin cuota compartida y sin simular timeouts.
- **Sin control de conciliación en línea**: los duplicados se detectaron 3 horas después (L25), aunque a las 06:05 ya había más abonos que CDT (L08).

### Defecto independiente en el cliente (L28–L29)

El cliente 2.3 muestra antes de confirmar un neto calculado con interés simple (`tasaEA × plazo / 365`) y una tabla de tasas incluida en su código. Con plazos menores a un año, el interés simple **siempre da más** que el compuesto efectivo anual. Por ejemplo, 10.000.000 a 9,10 % por 92 días da 229.370 de interés simple contra 221.954 de interés compuesto. Además, la tabla de tasas se desactualiza cada vez que Tesorería cambia una tasa, y no aplica la retención.

Viola la norma del banco: el cliente acepta un valor que luego no recibe. **Capa: cliente.** No causó los duplicados, pero produjo las 96 quejas.

## Contención (inmediata, antes del próximo pago masivo)

1. **Reversar los abonos duplicados** con el core, conciliando por CDT. Cada reverso se comunica al cliente y lo coordina el defensor del consumidor. No se debita sin aviso.
2. **Congelar los cambios de L20**: volver a 1 intento, o reintentar solo con la misma referencia, hasta tener la idempotencia desplegada.
3. **Limitar el ritmo del liquidador** a un presupuesto acordado de la cuota. Por ejemplo, 20 tps con concurrencia máxima 20. Con ese ritmo, 8.300 abonos tardan unos 7 minutos.
4. **Quitar del GET la consulta de saldo al core**, o servirla desde caché o desde la base propia.
5. **En el cliente**: apagar el sondeo de 10 s (con un flag o una versión urgente) y quitar los reintentos inmediatos.
6. **SMS**: enviarlo **después** de que el abono quede confirmado, no a las 06:00.
7. **Monitor de conciliación en caliente**: alertar en cuanto los abonos aplicados superen a los CDT a pagar, y detener el liquidador.

## Acciones permanentes

### Servidor (cdt-api y su integración con el core)

| # | Acción | Qué evita |
|---|---|---|
| S1 | **Referencia estable por CDT y vencimiento** (`CDT-<id>-VENC-<fecha>`), sin número de intento, y `Idempotency-Key` con el mismo valor en todos los reintentos y reprocesos. | Que un reintento pague dos veces. |
| S2 | **Registrar la intención antes de llamar** (patrón outbox): en la misma transacción el CDT pasa a `PAGO_EN_CURSO` con su clave de idempotencia; el reproceso reutiliza la clave guardada. | Perder la clave entre corridas o réplicas. |
| S3 | **Distinguir "falló" de "no sé"**: un timeout deja el CDT en `PAGO_EN_CURSO` (resultado desconocido), no en `ERROR`. Solo un rechazo explícito del core es un error. | Reprocesar como fallido algo que el core ya aplicó. |
| S4 | **Limitador de ritmo y concurrencia acotada**, con un presupuesto de tps acordado con los demás productos del canal; espera exponencial con jitter entre reintentos; circuit breaker cuando la cola o los timeouts superen un umbral. | Inundar el core, perjudicar transferencias y pagos, y la realimentación de reintentos. |
| S5 | **Timeout coherente con el contrato del core** y reintentos limitados en tiempo total, no en cantidad. | Abandonar operaciones que el core todavía va a procesar. |
| S6 | **El GET no consulta el core**: saldos desde la base propia o una caché alimentada por eventos. *(La v2 de este repositorio ya lo hace.)* | Que la consulta compita con los pagos por la cuota. |
| S7 | **Conciliación automática después de cada corrida** (abonos por referencia = 1) y alerta si abonos > CDT a pagar. | Detectar a las 3 h lo que se pudo detectar en 5 min. |
| S8 | **Planificación por volumen**: el día anterior a un puente, calcular el volumen esperado y comenzar en una ventana de bajo tráfico del canal (por ejemplo, desde las 05:00), con el mismo limitador. | Concentrar el pico con el tráfico de la mañana. |

### Cliente (web)

| # | Acción | Qué evita |
|---|---|---|
| C1 | **Sin sondeo agresivo**: actualizar solo al abrir la pantalla, al volver a la pestaña o con un botón "Actualizar"; si se sondea, que sea cada ≥ 60 s, con espera exponencial y jitter, respetando `Retry-After`, y solo con la pestaña visible. | Multiplicar ×14 la carga durante un incidente. |
| C2 | **Reintentos con espera** (máximo 2, con espera exponencial), nunca inmediatos. | Tormenta de reintentos. |
| C3 | **No calcular con reglas propias**: tasas, mínimo y retención vienen del servidor, con la misma fórmula de interés compuesto. *(La v2 ya lo hace: `oferta` en el GET y `liquidacion.ts` probado contra el servidor.)* | Prometer un neto que no se paga (L28–L29). |
| C4 | **Mostrar el estado real del pago** ("pago en proceso", con hora estimada) en vez de dejar al cliente adivinando. | Visitas repetidas y llamadas (L27). |

## Cómo verificaría antes de enero que no se repite

Fecha límite: **martes 12 de enero de 2027** (L30). Propongo tener todo verificado el lunes 4 de enero, para que quede margen de corrección.

1. **Pruebas automáticas de idempotencia** en el liquidador:
   - Para un CDT, todos los intentos y reprocesos envían la misma referencia y la misma `Idempotency-Key`.
   - Un timeout deja el CDT en `PAGO_EN_CURSO`, no en `ERROR`.
2. **Simulador del core en el entorno de pruebas** que reproduce su contrato:
   - cuota de 60 tps compartida,
   - cola que procesa aunque quien llamó haya abandonado,
   - deduplicación por `Idempotency-Key`,
   - latencia inyectable.
3. **Prueba de carga del puente**, con margen del 20 %:
   - **10.000 vencimientos** (8.300 estimados × 1,2), más tráfico simultáneo de GET (10.000/min) y de otros productos sobre la misma cuota.
   - Criterios de aceptación:
     - **Abonos aplicados = CDT a pagar (0 duplicados).**
     - 100 % `PAGADO` antes de las 07:00.
     - Cero rechazos por cuota a otros productos.
     - p95 del GET ≤ 150 ms.
4. **Pruebas de caos** sobre la misma carga:
   - latencia del core > timeout,
   - caída de la réplica que liquida a mitad de la corrida,
   - reinicio del liquidador.
   - Criterio: **siguen en 0 duplicados.**
5. **Ensayo general (game day)** en preproducción con un volumen similar al de producción, el runbook de contención y los roles asignados (quién detiene el liquidador y quién concilia).
6. **Cliente**:
   - prueba automática de que no hay más de 1 petición por minuto por sesión,
   - de que los reintentos esperan,
   - de que el neto mostrado coincide con el liquidado (los tres ejemplos del enunciado).
7. **Monitoreo listo el día 12**: tablero con cola del core, abonos aplicados frente a CDT a pagar y estados de los CDT, y alerta que detiene el liquidador si hay un abono de más.
