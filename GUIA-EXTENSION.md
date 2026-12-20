# Guía de extensión: instrucción al vencimiento (abonar o renovar)

Para: un desarrollador que entra al proyecto y debe agregar, sin ayuda, que el cliente elija al abrir el CDT qué pasa cuando vence:

- **ABONAR**: el neto se abona en la cuenta de origen. Es el comportamiento actual.
- **RENOVAR**: se abre un CDT nuevo por el mismo plazo.

Lee primero `README.md` (cómo correr todo) y las decisiones D-02, D-05 y D-21 de `DECISIONES.md`.

## 1. Entiende la arquitectura antes de tocar código

El servidor sigue la **arquitectura hexagonal**: las dependencias apuntan siempre hacia adentro.

```
infrastructure (web, persistencia, config)  →  application (casos de uso, puertos)  →  domain (reglas puras)
```

- `domain` **no conoce** Spring, la base de datos ni HTTP. Si te encuentras importando `org.springframework` en `domain`, estás en el lugar equivocado.
- Un cambio de negocio se implementa **de adentro hacia afuera**: base de datos → dominio → caso de uso → adaptadores → API → pantalla. Cada paso compila y tiene pruebas antes de pasar al siguiente.

## 2. Decisiones de negocio que debes confirmar primero

No escribas código hasta tener estas respuestas por escrito (en el ticket o en `DECISIONES.md`). Entre paréntesis está lo que esta guía asume:

| Pregunta | Supuesto de esta guía |
|---|---|
| ¿La instrucción es obligatoria al abrir? | **No en la API, sí en la pantalla.** Si un cliente antiguo de la API no la envía, vale `ABONAR` (compatibilidad hacia atrás). La pantalla obliga a elegir. |
| ¿Qué se renueva: el neto o solo el capital? | **El neto** (capital + intereses − retención). |
| ¿Con qué tasa se renueva? | **La vigente el día del vencimiento** para ese plazo. La tasa aceptada solo es fija durante *su* plazo. |
| ¿Se puede cambiar la instrucción después de abrir? | **No en esta entrega.** Si se pide, va en un endpoint aparte. |

## 3. Orden de trabajo y archivos por capa

Rutas relativas a `cdt-api/src/main/java/co/bancoceiba/cdt_api/` (servidor) y `cdt-web/src/app/cdts/` (cliente). Haz **un commit por paso**, con su prueba (ver sección 5).

### Paso 1. Base de datos: migración nueva

**Crear** `cdt-api/src/main/resources/db/migration/V3__instruccion_vencimiento.sql`:

```sql
ALTER TABLE cdt
    ADD COLUMN instruccion_vencimiento VARCHAR(10) NOT NULL DEFAULT 'ABONAR'
        CONSTRAINT ck_cdt_instruccion CHECK (instruccion_vencimiento IN ('ABONAR', 'RENOVAR'));
```

- El `DEFAULT 'ABONAR'` da un valor válido a los CDT que ya existen.
- El `CHECK` hace que la base rechace valores inválidos aunque el código falle (es la misma idea de `ck_cdt_neto` en V1).

### Paso 2. Dominio

**Crear** `domain/model/InstruccionVencimiento.java`:

```java
package co.bancoceiba.cdt_api.domain.model;

/** Qué pasa con el CDT al vencer. */
public enum InstruccionVencimiento { ABONAR, RENOVAR }
```

**Modificar** `domain/model/Cdt.java`:

- Agrega el componente `InstruccionVencimiento instruccionVencimiento` al record (después de `estado`).
- Agrega `Objects.requireNonNull(instruccionVencimiento, "instruccionVencimiento")` en el constructor compacto.
- Agrega el parámetro a la fábrica `Cdt.abrir(...)` y pásalo al constructor.

**Pruebas:** `cdt-api/src/test/java/.../domain/model/CdtTest.java` (nuevo). Comprueba que `abrir` conserva la instrucción y que un `null` lanza una excepción.

### Paso 3. Caso de uso (application)

**Modificar** `application/port/in/AbrirCdtUseCase.java`: agrega `InstruccionVencimiento instruccionVencimiento` al record `SolicitudApertura`.

**Modificar** `application/service/AbrirCdtService.java`: pasa `s.instruccionVencimiento()` a `Cdt.abrir(...)`.

- No agregues validaciones nuevas aquí: el tipo `enum` ya garantiza un valor válido, y la obligatoriedad se resuelve en la capa web (paso 5).
- **No cambies el orden de validaciones** (D-09).

**Pruebas:** en `application/service/CasosDeUsoTest.java`:

- Actualiza el helper `solicitud(...)` y las dos llamadas directas a `new SolicitudApertura(...)` (líneas ~99 y ~105).
- Agrega un caso que abre con `RENOVAR` y verifica que el CDT guardado en `Fakes` lo tiene.

### Paso 4. Persistencia

**Modificar** `infrastructure/adapter/out/persistence/CdtR2dbcAdapter.java`:

- Agrega `instruccion_vencimiento` a la constante `COLUMNAS`. El `SELECT` y el `INSERT` la usan, así que los dos quedan alineados.
- En el `INSERT`, agrega el parámetro y su `bind(..., cdt.instruccionVencimiento().name())`.
- En el mapeo de la fila agrega `InstruccionVencimiento.valueOf(row.get("instruccion_vencimiento", String.class))`.

**Pruebas:** las de integración del paso 6 cubren el viaje de ida y vuelta a PostgreSQL.

### Paso 5. API (adaptador web)

**Modificar** `infrastructure/adapter/in/web/dto/AperturaRequest.java`: agrega el campo opcional `InstruccionVencimiento instruccionVencimiento` (sin `@NotNull`, por la compatibilidad hacia atrás).

**Modificar** `infrastructure/adapter/in/web/CdtController.java`: al crear `SolicitudApertura`, usa el valor recibido o `ABONAR` si viene `null`:

```java
Objects.requireNonNullElse(req.instruccionVencimiento(), InstruccionVencimiento.ABONAR)
```

**Modificar** los DTO de respuesta para devolver la instrucción:

- `dto/CdtAbiertoResponse.java`: agrega el campo y llénalo en su fábrica.
- `dto/ConsultaResponse.java`, record `CdtDto`: agrega el campo y llénalo en `desde(...)`.

**No hace falta tocar `ManejadorErrores`.** Un valor como `"PAGAR"` hace que Jackson no pueda convertir el enum; el manejador ya responde **400 `VALIDACION`** con `{ "campo": "instruccionVencimiento", "codigo": "TIPO_INVALIDO" }`. Escribe la prueba para comprobarlo.

### Paso 6. Pruebas de integración del servidor

En `infrastructure/adapter/in/web/CdtApiIntegracionTest.java`, clase `Abrir`:

1. `POST` con `"instruccionVencimiento": "RENOVAR"` → 201 con el campo en la respuesta; después, el `GET` lo muestra en el CDT nuevo.
2. `POST` sin el campo → 201 con `ABONAR` (compatibilidad).
3. `POST` con `"PAGAR"` → 400 `VALIDACION`, campo `instruccionVencimiento`, código `TIPO_INVALIDO`.

Y en la clase `Consultar`: los CDT semilla salen con `ABONAR` (lo garantiza el `DEFAULT` de la migración).

Corre `./mvnw test` y no sigas hasta que todo esté verde.

### Paso 7. Cliente: modelo y formulario

**Modificar** `data/modelos.ts`:

```ts
export type InstruccionVencimiento = 'ABONAR' | 'RENOVAR';
// En Cdt:               instruccionVencimiento: InstruccionVencimiento;
// En SolicitudApertura: instruccionVencimiento: InstruccionVencimiento;
```

**Modificar** `abrir-cdt/abrir-cdt.ts`:

- Agrega al `FormGroup` el control `instruccionVencimiento: new FormControl<InstruccionVencimiento | null>(null, { validators: [Validators.required] })`. El nombre debe ser **idéntico** al del servidor: así los errores del servidor caen solos junto al campo (D-21).
- Agrega `'instruccionVencimiento'` al tipo `Campo`, al bucle que limpia `erroresServidor` en `ngOnInit` y a los mensajes de `mensajeError` (por ejemplo, `'Elige qué hacemos al vencer.'`).
- En `calcularResumen` incluye la instrucción; en `confirmar` envíala en el cuerpo del `POST`.

**Modificar** `abrir-cdt/abrir-cdt.html`:

- Un `fieldset` con `legend` "Al vencer" y dos radios ("Abonar el neto en mi cuenta" y "Renovar por el mismo plazo"). Copia el patrón del fieldset de plazo: `id` único por radio, `label for`, `aria-invalid` y `aria-describedby` apuntando al error.
- En el resumen (`dl.resumen__datos`) agrega `Al vencer` con el texto elegido. Si es `RENOVAR`, agrega una ayuda: "Se renovará con la tasa vigente ese día."

**Modificar** `mis-cdts/mis-cdts.html`: agrega la columna "Al vencer" a la tabla de CDT, con su `th scope="col"`.

**Modificar** `ui/mensajes.ts`: no hay códigos nuevos (`TIPO_INVALIDO` ya existe). Revísalo de todas formas.

### Paso 8. Pruebas del cliente

- `abrir-cdt/abrir-cdt.spec.ts`:
  - actualiza `llenar(...)` para elegir la instrucción;
  - "exige todos los campos" debe mostrar también el error de la instrucción;
  - el `POST` lleva `instruccionVencimiento`;
  - el resumen muestra la elección;
  - la prueba de axe sigue sin violaciones.
- `mis-cdts/mis-cdts.spec.ts` y `testing/datos.ts`: agrega el campo a los datos de prueba y verifica la columna nueva.

Corre `npx ng test --watch=false`.

### Paso 9. Documentación

- `DECISIONES.md`: una entrada nueva con las respuestas de la sección 2 y sus alternativas.
- `README.md`: agrega el campo al ejemplo del `POST`.

## 4. Lo que NO está en esta entrega (y por qué importa)

Guardar la instrucción no la ejecuta: quien la usa es el **liquidador de vencimientos**. Cuando se implemente la renovación, debe respetar todo lo aprendido en `INCIDENTE.md`:

- **Idempotencia**: el abono o la renovación de un CDT en una fecha se hace una sola vez, con una referencia estable `CDT-<id>-VENC-<fecha>` y una `Idempotency-Key`. Nunca uses una referencia por intento.
- Un timeout es "resultado desconocido", no "fallo".
- **Ritmo limitado** hacia el core.
- La renovación crea el CDT nuevo y marca `PAGADO` el anterior **en la misma transacción**.

## 5. Pruebas mínimas antes de abrir el PR

| Capa | Prueba | Archivo |
|---|---|---|
| Dominio | `abrir` conserva la instrucción; `null` falla | `CdtTest.java` |
| Caso de uso | abre con `RENOVAR`; abre con `ABONAR` | `CasosDeUsoTest.java` |
| API + BD | `RENOVAR` → 201 y aparece en el GET; sin campo → `ABONAR`; `"PAGAR"` → 400 `TIPO_INVALIDO` | `CdtApiIntegracionTest.java` |
| Cliente | obligatoria en el formulario; viaja en el POST; aparece en el resumen y en la tabla; axe sin violaciones | `abrir-cdt.spec.ts`, `mis-cdts.spec.ts` |

Antes de pedir revisión: `./mvnw test` y `npx ng test --watch=false` en verde, y prueba manual en `http://localhost:4200`.

## 6. Errores comunes

1. **Editar `V1__esquema.sql` en vez de crear `V3`.** Flyway guarda una suma de verificación de cada migración aplicada; si cambias una ya aplicada, la app **no arranca** en ningún ambiente donde ya corrió. Las migraciones son inmutables: siempre una nueva.
2. **Agregar la columna sin `DEFAULT`.** `ADD COLUMN ... NOT NULL` sin valor por defecto falla si la tabla ya tiene filas (los CDT semilla, y en producción, los reales).
3. **Olvidar una de las tres partes del adaptador** (`COLUMNAS`, `bind` del `INSERT` y mapeo de la fila). Compila, pero el valor se pierde o la consulta falla en ejecución. Solo lo detecta la prueba de integración: por eso es obligatoria.
4. **Usar `String` en vez del enum en el dominio.** Pierdes la validación de tipo y aparecen valores como `"renovar"` o `"RENOVACION"`. El texto solo existe en los bordes: en la base y en el JSON.
5. **Poner `@NotNull` en `AperturaRequest`.** Rompe a los clientes que ya usan la API sin el campo. La obligatoriedad va en la pantalla; el servidor aplica el valor por defecto.
6. **Nombrar distinto el control del formulario** (por ejemplo `instruccion` en vez de `instruccionVencimiento`). Los errores del servidor ya no caen junto al campo.
7. **Validar solo en el cliente.** El servidor es la autoridad: el enum en la API y el `CHECK` en la base protegen aunque alguien llame la API sin la pantalla.
8. **Radios sin `fieldset`/`legend` o sin `label for`.** El lector de pantalla anuncia "Abonar" sin decir a qué pregunta responde, y axe lo marca. Copia el patrón del plazo.
9. **Decidir la tasa de renovación en la pantalla.** La tasa del día del vencimiento solo la conoce el servidor en ese momento. El cliente nunca guarda ni calcula tasas propias (fue una de las causas de las quejas, ver L29 en `INCIDENTE.md`).
10. **Un solo commit gigante.** Un commit por paso, con su prueba: si algo falla en revisión, se ve exactamente en qué capa.
