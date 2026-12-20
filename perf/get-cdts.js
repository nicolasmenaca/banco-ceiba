// Medición de rendimiento del endpoint más exigido: GET /api/v1/cdts.
// Requisito: con 50 usuarios concurrentes, p95 <= 150 ms.
// Uso: k6 run perf/get-cdts.js   (con la API corriendo en localhost:8080)
import http from 'k6/http';
import { check } from 'k6';

const URL = __ENV.API_URL || 'http://localhost:8080/api/v1/cdts';

export const options = {
  scenarios: {
    consulta: {
      executor: 'constant-vus',
      vus: 50,
      duration: '30s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<=150'],
    http_req_failed: ['rate<0.01'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const res = http.get(URL, { headers: { 'X-Cliente-Id': 'c-48d2a1' } });
  check(res, {
    'status 200': (r) => r.status === 200,
    'trae la oferta': (r) => r.json('oferta.plazos.#') === 3,
  });
}
