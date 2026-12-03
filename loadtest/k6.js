// k6 load test for the property-management API.
//
// Run:
//   k6 run -e BASE_URL=https://staging.example.com \
//          -e ADMIN_EMAIL=admin@example.com \
//          -e ADMIN_PASSWORD='ChangeMe123!' \
//          loadtest/k6.js
//
// The test is read-heavy by design. It never triggers the rent run or creates money movements
// against shared data. Point BASE_URL at an environment seeded with a load-test property.

import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Trend, Rate } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const ADMIN_EMAIL = __ENV.ADMIN_EMAIL || 'admin@example.com';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'ChangeMe123!';
const PROPERTY_ID = __ENV.PROPERTY_ID || '';

const dashboardTrend = new Trend('flow_dashboard_ms');
const leaseTrend = new Trend('flow_leases_ms');
const invoiceTrend = new Trend('flow_invoices_ms');
const workOrderTrend = new Trend('flow_work_orders_ms');
const statementTrend = new Trend('flow_statements_ms');
const errorRate = new Rate('flow_errors');

export const options = {
  scenarios: {
    sustained: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '2m', target: 50 },
        { duration: '20m', target: 50 },
        { duration: '1m', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'flow_dashboard_ms': ['p(95)<500'],
    'flow_leases_ms': ['p(95)<400'],
    'flow_invoices_ms': ['p(95)<800'],
    'flow_work_orders_ms': ['p(95)<600'],
    'flow_statements_ms': ['p(95)<1500'],
  },
};

function login() {
  const response = http.post(`${BASE_URL}/api/v1/auth/login`, JSON.stringify({
    email: ADMIN_EMAIL,
    password: ADMIN_PASSWORD,
  }), { headers: { 'Content-Type': 'application/json' } });
  check(response, { 'login ok': (r) => r.status === 200 });
  return response.json('accessToken');
}

function authHeaders(token) {
  return { headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' } };
}

export function setup() {
  const token = login();
  const properties = http.get(`${BASE_URL}/api/v1/properties?size=1`, authHeaders(token));
  check(properties, { 'properties ok': (r) => r.status === 200 });
  const items = properties.json('items') || [];
  return { token, propertyId: PROPERTY_ID || (items.length ? items[0].id : '') };
}

export default function (data) {
  const token = data.token;
  const propertyId = data.propertyId;

  group('dashboard', () => {
    const started = Date.now();
    const response = http.get(`${BASE_URL}/api/v1/properties?size=20`, authHeaders(token));
    dashboardTrend.add(Date.now() - started);
    errorRate.add(response.status >= 500);
    check(response, { 'dashboard 200': (r) => r.status === 200 });
  });

  group('leases', () => {
    const started = Date.now();
    const response = http.get(
      `${BASE_URL}/api/v1/properties/${propertyId}/leases?size=20`, authHeaders(token));
    leaseTrend.add(Date.now() - started);
    errorRate.add(response.status >= 500);
    check(response, { 'leases 200': (r) => r.status === 200 });
  });

  group('invoices', () => {
    const started = Date.now();
    const response = http.get(
      `${BASE_URL}/api/v1/properties/${propertyId}/invoices?size=20`, authHeaders(token));
    invoiceTrend.add(Date.now() - started);
    errorRate.add(response.status >= 500);
    check(response, { 'invoices 200': (r) => r.status === 200 });
  });

  group('work orders', () => {
    const started = Date.now();
    const response = http.get(
      `${BASE_URL}/api/v1/properties/${propertyId}/work-orders?size=20`, authHeaders(token));
    workOrderTrend.add(Date.now() - started);
    errorRate.add(response.status >= 500);
    check(response, { 'work orders 200': (r) => r.status === 200 });
  });

  group('statements', () => {
    const started = Date.now();
    const response = http.get(
      `${BASE_URL}/api/v1/properties/${propertyId}/reports/rent-roll`, authHeaders(token));
    statementTrend.add(Date.now() - started);
    errorRate.add(response.status >= 500);
    check(response, { 'rent roll 200': (r) => r.status === 200 });
  });

  sleep(1);
}
