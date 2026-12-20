# Banco Ceiba — CDT digital (DS-FS-20261218-3uqw)

Corte vertical para consultar y abrir CDT: API reactiva (Spring Boot 3 + WebFlux + R2DBC + PostgreSQL) y pantalla "Mis CDT" en Angular.

| Carpeta | Contenido |
|---|---|
| `cdt-api/` | Servidor: `GET` y `POST /api/v1/cdts` |
| `cdt-web/` | Cliente Angular: pantalla Mis CDT y formulario Abrir CDT |
| `perf/` | Medición de rendimiento con k6 |
| `DECISIONES.md` | Supuestos y decisiones con sus alternativas |
| `INCIDENTE.md` | Análisis del incidente de vencimientos de la versión 1 |
| `RIESGOS.md` | Riesgos técnicos del corte, con mitigación y verificación |
| `GUIA-EXTENSION.md` | Cómo agregar la instrucción al vencimiento (abonar o renovar) |

## Requisitos

- **JDK 21** con `JAVA_HOME` apuntando a él (`java -version` debe mostrar 21).
- **Docker Desktop** en marcha. Lo usan la base de datos y las pruebas de integración (Testcontainers).
- No hace falta instalar Maven: el proyecto trae `mvnw`.
- **Node.js 20.19+ o 22+** (probado con Node 24) para el cliente.

## Ejecutar

```bash
# Terminal 1: API en http://localhost:8080
cd cdt-api
./mvnw spring-boot:run

# Terminal 2: cliente en http://localhost:4200
cd cdt-web
npm install
npm start
```

El cliente llama a `/api` y el servidor de desarrollo de Angular lo reenvía a `localhost:8080` (`cdt-web/proxy.conf.json`), así que no hace falta CORS. La sesión es simulada: el cliente envía `X-Cliente-Id: c-48d2a1`, como lo haría la puerta de enlace.

Al arrancar, la app levanta PostgreSQL 16 con `compose.yaml` y Flyway crea el esquema y carga los datos de ejemplo. La API queda en `http://localhost:8080`.

La base se publica en el puerto **5433** para no chocar con un PostgreSQL local en el 5432. Para levantarla o bajarla a mano:

```bash
docker compose up -d       # levantar
docker compose down -v     # bajar y borrar los datos (vuelve a los datos iniciales)
```

## Probar

Servidor: un solo comando ejecuta todas las pruebas (dominio, casos de uso e integración HTTP contra un PostgreSQL real).

```bash
cd cdt-api
./mvnw test
```

Cliente: pruebas de componentes, de la liquidación y la **revisión automática de accesibilidad con axe-core** (reglas WCAG 2.x A/AA) sobre la pantalla y el formulario.

```bash
cd cdt-web
npx ng test --watch=false
```

## Medir rendimiento

Requiere [k6](https://k6.io) (`scoop install k6` o `winget install k6`) y la API corriendo.

```bash
k6 run perf/get-cdts.js
```

El script simula 50 usuarios concurrentes durante 30 s contra `GET /api/v1/cdts`. Falla si el p95 supera 150 ms o si más del 1 % de las peticiones dan error.

| Corrida (equipo local, JVM caliente) | p95 | p99 | Peticiones/s | Errores |
|---|---|---|---|---|
| 2026-12-19 | 104 ms | 158 ms | 715 | 0 % |

## Usar la API

El cliente se identifica con la cabecera `X-Cliente-Id`, que en producción propaga la puerta de enlace.

```bash
# Consultar cuentas habilitadas, oferta del día y CDT del cliente
curl -i -H "X-Cliente-Id: c-48d2a1" http://localhost:8080/api/v1/cdts

# Abrir un CDT
curl -i -X POST http://localhost:8080/api/v1/cdts \
  -H "X-Cliente-Id: c-48d2a1" -H "Content-Type: application/json" \
  -d '{"cuentaId":"8f2c41d0-0000-4000-8000-000000004821","monto":5000000,"plazoDias":180,"tasaEA":9.60}'
```

| Código | HTTP | Cuándo |
|---|---|---|
| `VALIDACION` | 400 | Falta un campo, tiene un tipo inválido, decimales de más o un campo no permitido |
| `CLIENTE_NO_ENCONTRADO` | 404 | Sin `X-Cliente-Id` o cliente sin cuentas |
| `CUENTA_NO_ENCONTRADA` | 404 | La cuenta no existe o es de otro cliente |
| `TASA_ACTUALIZADA` | 409 | La tasa vigente es menor que la enviada (la respuesta incluye `tasaVigente`) |
| `CUENTA_NO_HABILITADA` | 422 | Cuenta inactiva o embargada |
| `PLAZO_NO_OFRECIDO` | 422 | El plazo no está en la oferta |
| `MONTO_INFERIOR_AL_MINIMO` | 422 | Monto menor que el mínimo configurado |
| `SALDO_INSUFICIENTE` | 422 | El monto supera el saldo disponible |

## Configuración

Las tasas por plazo, el monto mínimo, el porcentaje de retención y los festivos están en `cdt-api/src/main/resources/application.yml`, bajo `tesoreria`.

## Solución de problemas

- **`No compiler is provided ... JRE rather than a JDK`:** `JAVA_HOME` no apunta a un JDK 21.
- **`Could not find a valid Docker environment`:** Docker Desktop no está en marcha.
- **`la autentificación password falló para el usuario "cdt"`:** otro PostgreSQL ocupa el puerto. Revisá que el contenedor publique el 5433 (`docker ps`) y recrealo con `docker compose up -d`.
