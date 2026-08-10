/**
 * Lightweight tests for the Pastey Worker — runs with plain `node`, no test framework.
 *
 * Mocks the Cloudflare Workers runtime (Request, Response, crypto) and a KV namespace,
 * then exercises the worker's fetch() handler directly.
 */

import { assert, assertEquals, assertThrows } from './assert.js';
import worker from '../src/index.js';

// --- Mock KV namespace ---

function createMockKV() {
  const store = new Map();
  return {
    store,
    async get(key, type) {
      const entry = store.get(key);
      if (entry === undefined) return null;
      if (type === 'arrayBuffer') return entry.buffer.slice(0);
      return new TextDecoder().decode(entry);
    },
    async put(key, value, options) {
      let bytes;
      if (value instanceof ArrayBuffer) bytes = new Uint8Array(value);
      else if (value instanceof Uint8Array) bytes = value;
      else bytes = new TextEncoder().encode(value);
      store.set(key, bytes);
      // Simulate TTL by scheduling deletion (tests can check the option was passed)
      store.set(key + '::ttl', options?.expirationTtl ?? null);
    },
  };
}

// --- Mock Request/Response (subset of Workers runtime) ---

class MockRequest {
  constructor(url, init = {}) {
    this.url = url;
    this.method = (init.method || 'GET').toUpperCase();
    this._body = init.body || null;
    this.headers = new Map();
    if (init.headers) {
      for (const [k, v] of Object.entries(init.headers)) {
        this.headers.set(k.toLowerCase(), v);
      }
    }
  }

  async arrayBuffer() {
    if (this._body === null) return new ArrayBuffer(0);
    if (this._body instanceof ArrayBuffer) return this._body;
    if (this._body instanceof Uint8Array) return this._body.buffer;
    return new TextEncoder().encode(String(this._body)).buffer;
  }
}

globalThis.Request = MockRequest;
globalThis.Response = class MockResponse {
  constructor(body, init = {}) {
    this.body = body;
    this.status = init.status || 200;
    this.headers = new Map();
    if (init.headers) {
      for (const [k, v] of Object.entries(init.headers)) {
        this.headers.set(k.toLowerCase(), v);
      }
    }
  }

  async text() {
    if (this.body === null) return '';
    if (this.body instanceof ArrayBuffer) return new TextDecoder().decode(this.body);
    if (this.body instanceof Uint8Array) return new TextDecoder().decode(this.body);
    return String(this.body);
  }

  async arrayBuffer() {
    if (this.body === null) return new ArrayBuffer(0);
    if (this.body instanceof ArrayBuffer) return this.body;
    if (this.body instanceof Uint8Array) return this.body.buffer;
    return new TextEncoder().encode(String(this.body)).buffer;
  }
};

// crypto.getRandomValues is available in Node 19+, but provide fallback
if (!globalThis.crypto) {
  const { webcrypto } = await import('node:crypto');
  globalThis.crypto = webcrypto;
}

// --- URL polyfill for the worker's `new URL()` ---
globalThis.URL = globalThis.URL || (await import('node:url')).URL;

// --- Tests ---

const BASE = 'https://paste.example.com';
const env = { PASTES: createMockKV() };

async function testCreatePaste() {
  const text = 'hello world 🐖';
  const request = new MockRequest(`${BASE}/`, {
    method: 'POST',
    body: text,
  });

  const response = await worker.fetch(request, env);
  assertEquals(201, response.status, 'create paste should return 201');
  assert(response.headers.get('content-type').includes('text/plain'), 'should return text/plain');

  const pasteUrl = (await response.text()).trim();
  assert(pasteUrl.startsWith('https://paste.example.com/'), `paste URL should start with our host: ${pasteUrl}`);

  const id = pasteUrl.split('/').pop();
  assert(id.length === 8, `paste ID should be 8 chars: ${id}`);

  // Verify content was stored
  const stored = await env.PASTES.get(id, 'text');
  assertEquals(text, stored, 'stored paste content should match uploaded text');

  // Verify TTL was set
  const ttl = env.PASTES.store.get(id + '::ttl');
  assert(ttl !== null, 'TTL should be set on paste');

  console.log('  ✓ createPaste: POST / returns 201 with valid paste URL');
}

async function testReadPaste() {
  // Create a paste first
  const text = 'readable paste content';
  const createReq = new MockRequest(`${BASE}/`, { method: 'POST', body: text });
  const createRes = await worker.fetch(createReq, env);
  const pasteUrl = (await createRes.text()).trim();
  const id = pasteUrl.split('/').pop();

  // Now read it
  const readReq = new MockRequest(`${BASE}/${id}`, { method: 'GET' });
  const readRes = await worker.fetch(readReq, env);

  assertEquals(200, readRes.status, 'read paste should return 200');
  assert(readRes.headers.get('content-type').includes('text/plain'), 'read should return text/plain');
  assertEquals(text, await readRes.text(), 'read content should match created content');

  console.log('  ✓ readPaste: GET /{id} returns stored content');
}

async function testReadNonExistent() {
  const req = new MockRequest(`${BASE}/nonexist`, { method: 'GET' });
  const res = await worker.fetch(req, env);
  assertEquals(404, res.status, 'non-existent paste should return 404');

  console.log('  ✓ readNonExistent: GET /{invalid-id} returns 404');
}

async function testEmptyBodyRejected() {
  const req = new MockRequest(`${BASE}/`, { method: 'POST', body: null });
  const res = await worker.fetch(req, env);
  assertEquals(400, res.status, 'empty paste body should return 400');

  console.log('  ✓ emptyBodyRejected: POST / with no body returns 400');
}

async function testHealthCheck() {
  const req = new MockRequest(`${BASE}/`, { method: 'GET' });
  const res = await worker.fetch(req, env);
  assertEquals(200, res.status, 'health check should return 200');
  assert((await res.text()).includes('Pastey Worker OK'), 'health check body should contain OK');

  console.log('  ✓ healthCheck: GET / returns 200 with OK');
}

async function testMethodNotAllowed() {
  const req = new MockRequest(`${BASE}/`, { method: 'DELETE' });
  const res = await worker.fetch(req, env);
  assertEquals(405, res.status, 'DELETE should return 405');

  console.log('  ✓ methodNotAllowed: unsupported method returns 405');
}

async function testCorsPreflight() {
  const req = new MockRequest(`${BASE}/`, { method: 'OPTIONS' });
  const res = await worker.fetch(req, env);
  assertEquals(204, res.status, 'OPTIONS should return 204');
  assertEquals('*', res.headers.get('access-control-allow-origin'), 'CORS should allow all origins');

  console.log('  ✓ corsPreflight: OPTIONS returns 204 with CORS headers');
}

async function testPreservesUnicode() {
  const text = ' emoji: 🐖✅🎉\nlines:\n  one\n  two';
  const createReq = new MockRequest(`${BASE}/`, { method: 'POST', body: text });
  const createRes = await worker.fetch(createReq, env);
  const pasteUrl = (await createRes.text()).trim();
  const id = pasteUrl.split('/').pop();

  const readReq = new MockRequest(`${BASE}/${id}`, { method: 'GET' });
  const readRes = await worker.fetch(readReq, env);
  assertEquals(text, await readRes.text(), 'unicode and whitespace should be preserved exactly');

  console.log('  ✓ preservesUnicode: UTF-8 and multiline content survives round-trip');
}

async function testIdFormat() {
  const createReq = new MockRequest(`${BASE}/`, { method: 'POST', body: 'id test' });
  const createRes = await worker.fetch(createReq, env);
  const pasteUrl = (await createRes.text()).trim();
  const id = pasteUrl.split('/').pop();
  assert(/^[a-z2-7]{8}$/.test(id), `ID should match base32 lowercase pattern: ${id}`);

  console.log('  ✓ idFormat: paste ID matches expected base32 lowercase pattern');
}

async function testInvalidIdRejected() {
  // Too long
  const req = new MockRequest(`${BASE}/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa`, { method: 'GET' });
  const res = await worker.fetch(req, env);
  assertEquals(404, res.status, 'invalid ID format should return 404');

  console.log('  ✓ invalidIdRejected: overlong ID returns 404');
}

// --- Runner ---

const tests = [
  testCreatePaste,
  testReadPaste,
  testReadNonExistent,
  testEmptyBodyRejected,
  testHealthCheck,
  testMethodNotAllowed,
  testCorsPreflight,
  testPreservesUnicode,
  testIdFormat,
  testInvalidIdRejected,
];

let passed = 0;
let failed = 0;

for (const test of tests) {
  try {
    await test();
    passed++;
  } catch (error) {
    failed++;
    console.error(`  ✗ ${test.name}: ${error.message}`);
    console.error(error.stack);
  }
}

console.log(`\nWorker tests: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
