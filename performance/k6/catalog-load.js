import http from 'k6/http';
import { check, sleep } from 'k6';

const baseUrl = (__ENV.BASE_URL || '').replace(/\/+$/, '');
const targetVus = Number(__ENV.K6_VUS || 0);
const authorization = __ENV.K6_AUTHORIZED_TARGET;

if (!/^https:\/\/[^/]+$/i.test(baseUrl) || /TU-URL|TU-URL-REAL/i.test(baseUrl)) {
  throw new Error('Define BASE_URL como la URL HTTPS real de ngrok, sin rutas ni texto de ejemplo.');
}

const hostname = baseUrl.slice('https://'.length).toLowerCase();
if (!['.ngrok-free.dev', '.ngrok-free.app', '.ngrok.io'].some((suffix) => hostname.endsWith(suffix))) {
  throw new Error('Este escenario solo admite un hostname HTTPS de ngrok.');
}

if (authorization !== 'YES') {
  throw new Error('Confirma que administras el sistema objetivo con K6_AUTHORIZED_TARGET=YES.');
}

if (targetVus !== 50 && targetVus !== 300) {
  throw new Error('K6_VUS debe ser 50 o 300. Ejecuta cada nivel por separado.');
}

const stages = targetVus === 50
  ? [
      { duration: '30s', target: 10 },
      { duration: '30s', target: 25 },
      { duration: '30s', target: 50 },
      { duration: '2m', target: 50 },
      { duration: '30s', target: 0 },
    ]
  : [
      { duration: '1m', target: 50 },
      { duration: '1m', target: 100 },
      { duration: '1m', target: 200 },
      { duration: '2m', target: 300 },
      { duration: '3m', target: 300 },
      { duration: '1m', target: 0 },
    ];

export const options = {
  scenarios: {
    catalog: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages,
      gracefulRampDown: '30s',
    },
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)'],
};

export default function () {
  const response = http.get(`${baseUrl}/api/productos`, {
    headers: { Accept: 'application/json' },
    tags: { endpoint: 'catalogo-publico' },
    timeout: '15s',
  });

  let validCatalog = false;
  try {
    validCatalog = Array.isArray(response.json());
  } catch (_) {
    validCatalog = false;
  }

  check(response, {
    'catálogo responde HTTP 200': (r) => r.status === 200,
    'catálogo devuelve una lista JSON': () => validCatalog,
  });

  sleep(4 + Math.random() * 3);
}

export function handleSummary(data) {
  const timestamp = new Date().toISOString().replace(/[:.]/g, '-');
  const outputPath = `performance/results/catalog-${targetVus}-${timestamp}.json`;
  const generatedAt = new Date().toISOString();
  const evidence = {
    test: 'catalog-read-only',
    targetHost: hostname,
    virtualUsers: targetVus,
    generatedAt,
    summary: data,
  };

  return {
    [outputPath]: JSON.stringify(evidence, null, 2),
    stdout: JSON.stringify(evidence, null, 2),
  };
}
