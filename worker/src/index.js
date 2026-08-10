/**
 * Pastey Worker — paste.rs-compatible paste service on Cloudflare Workers + KV.
 *
 * POST /          → creates a paste from raw UTF-8 body, returns 201 + paste URL
 * GET  /{id}      → returns raw paste content (text/plain)
 * GET  /          → simple health/info page
 *
 * KV namespace: PASTES
 * Env vars:       PASTE_TTL_SECONDS (optional, default 7 days)
 */

const DEFAULT_TTL = 7 * 24 * 60 * 60; // 7 days in seconds
const MAX_PASTE_BYTES = 512 * 1024;     // 512 KB
const ID_LENGTH = 8;
const ID_ALPHABET = 'abcdefghijklmnopqrstuvwxyz234567'; // base32, no ambiguous chars

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const method = request.method.toUpperCase();

    // CORS preflight
    if (method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }

    // Health check
    if (url.pathname === '/' && method === 'GET') {
      return new Response('Pastey Worker OK\n', {
        status: 200,
        headers: { 'Content-Type': 'text/plain; charset=utf-8' },
      });
    }

    // Create paste — matches paste.rs: POST / with raw body
    if (url.pathname === '/' && method === 'POST') {
      return await createPaste(request, env, url);
    }

    // Read paste — GET /{id}
    if (method === 'GET') {
      return await readPaste(url, env);
    }

    return new Response('Method Not Allowed', { status: 405 });
  },
};

async function createPaste(request, env, url) {
  const body = await request.arrayBuffer();
  if (body.byteLength === 0) {
    return new Response('Empty paste body', { status: 400 });
  }
  if (body.byteLength > MAX_PASTE_BYTES) {
    return new Response('Paste body too large (max 512 KB)', { status: 413 });
  }

  const id = generateId();
  const ttl = parseInt(env.PASTE_TTL_SECONDS || String(DEFAULT_TTL), 10);

  await env.PASTES.put(id, body, { expirationTtl: ttl });

  // Build URL that the client will receive.
  // Use the request's host so it works on *.workers.dev or a custom domain.
  const pasteUrl = `${url.protocol}//${url.host}/${id}`;
  return new Response(pasteUrl, {
    status: 201,
    headers: {
      'Content-Type': 'text/plain; charset=utf-8',
      ...corsHeaders(),
    },
  });
}

async function readPaste(url, env) {
  const id = url.pathname.split('/')[1];
  if (!id || !isValidId(id)) {
    return new Response('Not Found', { status: 404 });
  }

  const value = await env.PASTES.get(id, 'arrayBuffer');
  if (value === null) {
    return new Response('Not Found', { status: 404 });
  }

  return new Response(value, {
    status: 200,
    headers: {
      'Content-Type': 'text/plain; charset=utf-8',
      ...corsHeaders(),
    },
  });
}

function generateId() {
  const bytes = new Uint8Array(ID_LENGTH);
  crypto.getRandomValues(bytes);
  let id = '';
  for (let i = 0; i < ID_LENGTH; i++) {
    id += ID_ALPHABET[bytes[i] % ID_ALPHABET.length];
  }
  return id;
}

function isValidId(id) {
  return /^[a-z2-7]{1,32}$/.test(id);
}

function corsHeaders() {
  return {
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
  };
}
