import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';
import exec from 'k6/execution';

const baseUrl = (__ENV.BASE_URL || '').replace(/\/+$/, '');
const maxVus = Number(__ENV.K6_MAX_VUS || 0);
const runId = __ENV.K6_RUN_ID || '';
const productId = Number(__ENV.TEST_PRODUCT_ID || 0);
const presentationId = Number(__ENV.TEST_PRESENTATION_ID || 0);
const stagingConfirmed = __ENV.K6_STAGING_CONFIRMED;

if (!/^https:\/\/[^/]+$/i.test(baseUrl) || /TU-URL|TU-URL-REAL/i.test(baseUrl)) {
  throw new Error('BASE_URL debe ser el origen HTTPS de ngrok, sin rutas ni texto de ejemplo.');
}

const hostname = baseUrl.slice('https://'.length).toLowerCase();
if (!['.ngrok-free.dev', '.ngrok-free.app', '.ngrok.io'].some((suffix) => hostname.endsWith(suffix))) {
  throw new Error('La prueba transaccional solo admite un hostname HTTPS de ngrok.');
}

if (stagingConfirmed !== 'YES') {
  throw new Error('Esta prueba escribe datos: confirma el staging aislado con K6_STAGING_CONFIRMED=YES.');
}

if (![1, 50, 100, 250, 500].includes(maxVus)) {
  throw new Error('K6_MAX_VUS debe ser 1, 50, 100, 250 o 500. Ejecuta cada nivel por separado.');
}

if (!/^[0-9]{5}$/.test(runId)) {
  throw new Error('K6_RUN_ID debe ser un identificador numérico único de exactamente 5 dígitos.');
}

if (!Number.isSafeInteger(productId) || productId < 1
    || !Number.isSafeInteger(presentationId) || presentationId < 1) {
  throw new Error('Define TEST_PRODUCT_ID y TEST_PRESENTATION_ID con IDs válidos del catálogo de staging.');
}

const accountChecks = new Counter('synthetic_account_created');
const loginChecks = new Counter('synthetic_login_succeeded');
const orderChecks = new Counter('synthetic_order_created');
const workflowFailures = new Counter('synthetic_workflow_failure');

const stages = maxVus === 1
  ? [
      { duration: '5s', target: 1 },
      { duration: '25s', target: 1 },
      { duration: '5s', target: 0 },
    ]
  : maxVus === 50
    ? [
      { duration: '30s', target: 10 },
      { duration: '30s', target: 25 },
      { duration: '30s', target: 50 },
      { duration: '2m', target: 50 },
      { duration: '30s', target: 0 },
    ]
    : [
      { duration: '1m', target: Math.round(maxVus * 0.1) },
      { duration: '1m', target: Math.round(maxVus * 0.2) },
      { duration: '1m', target: Math.round(maxVus * 0.4) },
      { duration: '1m', target: Math.round(maxVus * 0.7) },
      { duration: '2m', target: maxVus },
      { duration: '3m', target: maxVus },
      { duration: '1m', target: 0 },
    ];

export const options = {
  scenarios: {
    ecommerce: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages,
      gracefulRampDown: '30s',
    },
  },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)'],
};

let initialized = false;
let workflowReady = false;
let accessToken = '';
let syntheticUser = '';

function requestJson(method, path, body, token) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;
  const params = { headers, tags: { endpoint: path }, timeout: '20s' };
  const payload = body === undefined ? null : JSON.stringify(body);

  if (method === 'POST') return http.post(`${baseUrl}${path}`, payload, params);
  return http.get(`${baseUrl}${path}`, params);
}

function sleepBetweenActions() {
  sleep(4 + Math.random() * 3);
}

export default function () {
  if (initialized) {
    if (workflowReady) {
      const path = exec.vu.iterationInScenario % 2 === 0
        ? '/api/productos'
        : '/api/ventas/mis-pedidos';
      const response = requestJson('GET', path, undefined, accessToken);
      check(response, {
        [`${path} responde HTTP 200`]: (r) => r.status === 200,
      });
    }
    sleepBetweenActions();
    return;
  }

  initialized = true;
  const vuSuffix = String(exec.vu.idInTest).padStart(3, '0');
  syntheticUser = `k6-${runId}-${vuSuffix}`;
  const password = `K6-Temp-${runId}-Pw!`;
  const account = {
    nombre: 'Usuario',
    apellido: `Prueba${vuSuffix}`,
    dni: `${runId}${vuSuffix}`,
    correo: `${syntheticUser}@example.com`,
    telefono: `9${runId}${vuSuffix}`,
    direccion: 'Dirección sintética de pruebas',
    usuario: syntheticUser,
    password,
  };

  const registration = requestJson('POST', '/api/auth/register/cliente', account);
  const registrationOk = check(registration, {
    'registro sintético responde HTTP 201': (r) => r.status === 201,
  });
  accountChecks.add(registrationOk ? 1 : 0);
  if (!registrationOk) {
    workflowFailures.add(1);
    sleepBetweenActions();
    return;
  }

  const login = requestJson('POST', '/api/auth/login/cliente', {
    usuario: syntheticUser,
    password,
  });
  let loginBody = null;
  try {
    loginBody = login.json();
  } catch (_) {
    loginBody = null;
  }
  const loginOk = check(login, {
    'login del usuario sintético responde HTTP 200': (r) => r.status === 200,
    'login devuelve token': () => Boolean(loginBody && loginBody.token),
  });
  loginChecks.add(loginOk ? 1 : 0);
  if (!loginOk) {
    workflowFailures.add(1);
    sleepBetweenActions();
    return;
  }
  accessToken = loginBody.token;

  const catalog = requestJson('GET', '/api/productos');
  let selectedProduct = null;
  try {
    const products = catalog.json();
    if (Array.isArray(products)) {
      selectedProduct = products.find((product) => Number(product.id) === productId) || null;
    }
  } catch (_) {
    selectedProduct = null;
  }
  const productAvailable = check(catalog, {
    'catálogo responde HTTP 200': (r) => r.status === 200,
    'producto y presentación de prueba existen en catálogo': () => Boolean(
      selectedProduct
      && Array.isArray(selectedProduct.presentaciones)
      && selectedProduct.presentaciones.some((item) => Number(item.id) === presentationId),
    ),
  });
  if (!productAvailable) {
    workflowFailures.add(1);
    sleepBetweenActions();
    return;
  }

  const order = requestJson('POST', '/api/ventas/checkout', {
    descuento: 0,
    metodoPago: 'YAPE',
    observacion: `Prueba k6 ${runId}`,
    canal: 'WEB',
    tipoEntrega: 'DELIVERY',
    direccionEntrega: 'Dirección sintética de pruebas',
    items: [{ productoId, presentacionId: presentationId, cantidad: 1 }],
  }, accessToken);
  const orderOk = check(order, {
    'checkout sintético responde HTTP 201': (r) => r.status === 201,
  });
  orderChecks.add(orderOk ? 1 : 0);
  if (!orderOk) workflowFailures.add(1);
  workflowReady = true;
  sleepBetweenActions();
}

export function handleSummary(data) {
  const timestamp = new Date().toISOString().replace(/[:.]/g, '-');
  const generatedAt = new Date().toISOString();
  const evidence = {
    test: 'synthetic-ecommerce-flow',
    targetHost: hostname,
    maximumVirtualUsers: maxVus,
    runId,
    testProductId: productId,
    testPresentationId: presentationId,
    generatedAt,
    summary: data,
  };

  return {
    [`performance/results/ecommerce-${maxVus}-${runId}-${timestamp}.json`]:
      JSON.stringify(evidence, null, 2),
    stdout: JSON.stringify(evidence, null, 2),
  };
}
