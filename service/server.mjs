import http from 'node:http';
import { timingSafeEqual } from 'node:crypto';
import { fileURLToPath } from 'node:url';

const exhibits = new Map([
  ['solar', { id: 'solar', title: 'Órbita solar', description: 'Gira un satélite sobre una superficie y comparte la ficha con la TV.', color: '#F5AF63' }],
  ['lunar', { id: 'lunar', title: 'Órbita lunar', description: 'Explora el tono frío de una órbita alrededor de la Luna.', color: '#91BCFF' }],
]);
const validId = /^[a-z][a-z0-9-]{0,31}$/;
const requestId = /^[a-zA-Z0-9-]{16,64}$/;

async function readJson(request) {
  let body = '';
  for await (const chunk of request) {
    body += chunk.toString();
    if (body.length > 1024) return null;
  }
  return JSON.parse(body);
}

function matches(header, token) {
  if (!token || !header) return false;
  const provided = Buffer.from(header);
  const expected = Buffer.from('Bearer ' + token);
  return provided.length === expected.length && timingSafeEqual(provided, expected);
}

export function createService({ presenter, viewer, now = Date.now, ttl = 120_000 }) {
  if (!presenter || !viewer || presenter === viewer) throw new Error('Configure separate presenter and viewer tokens');
  let selection = { version: 0, exhibit: null, updatedAt: null };
  const requests = new Map();

  function expireState() {
    const time = now();
    if (selection.exhibit && time - selection.updatedAt >= ttl) {
      selection = { version: selection.version + 1, exhibit: null, updatedAt: null };
    }
    for (const [id, previous] of requests) {
      if (time - previous.time >= ttl) requests.delete(id);
    }
  }

  return http.createServer({ requestTimeout: 10_000, connectionsCheckingInterval: 2000 }, async (request, response) => {
    const send = (status, data) => {
      response.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
      response.end(JSON.stringify(data));
    };
    const deny = (status, error) => send(status, { error });

    const path = request.url;
    if (request.method === 'GET' && path === '/health') return send(200, { status: 'ok' });

    const role = matches(request.headers.authorization, presenter) ? 'presenter' :
      matches(request.headers.authorization, viewer) ? 'viewer' : null;
    if (!role) return deny(401, 'unauthorized');

    if (request.method === 'GET' && path.startsWith('/v1/exhibits/')) {
      const id = path.slice('/v1/exhibits/'.length);
      if (!validId.test(id)) return deny(400, 'invalid_id');
      return exhibits.has(id) ? send(200, exhibits.get(id)) : deny(404, 'not_found');
    }
    if (path !== '/v1/selection') return deny(404, 'not_found');
    if (request.method === 'GET') {
      expireState();
      return send(200, selection);
    }
    if (request.method !== 'PUT') return deny(405, 'method_not_allowed');
    if (role !== 'presenter') return deny(403, 'forbidden');

    let payload;
    try { payload = await readJson(request); } catch { return deny(400, 'invalid_json'); }
    const { id, version, key } = payload ?? {};
    if (typeof id !== 'string' || !validId.test(id) || !Number.isSafeInteger(version) ||
        typeof key !== 'string' || !requestId.test(key)) return deny(400, 'invalid_selection');
    if (!exhibits.has(id)) return deny(404, 'not_found');

    expireState();
    const previous = requests.get(key);
    if (previous) {
      return previous.id === id && previous.version === version
        ? send(200, selection) : deny(409, 'key_reused');
    }
    if (version !== selection.version) return deny(409, 'stale_selection');
    if (requests.size >= 512) return deny(429, 'try_later');
    selection = { version: version + 1, exhibit: exhibits.get(id), updatedAt: now() };
    requests.set(key, { id, version, time: selection.updatedAt });
    return send(200, selection);
  });
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  const { P10_PRESENTER_TOKEN, P10_VIEWER_TOKEN, P10_HOST = '127.0.0.1', P10_PORT = '8080' } = process.env;
  createService({ presenter: P10_PRESENTER_TOKEN, viewer: P10_VIEWER_TOKEN })
    .listen(Number(P10_PORT), P10_HOST, () => console.log('Órbita QR API listening on ' + P10_HOST + ':' + P10_PORT));
}
