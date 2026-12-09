import assert from 'node:assert/strict';
import { test } from 'node:test';
import { once } from 'node:events';
import { createService } from './server.mjs';

test('authorization, invalid and missing exhibits, races, retries and expiration', async (t) => {
  let now = 100;
  const server = createService({ presenter: 'test-mobile', viewer: 'test-tv', now: () => now, ttl: 60 });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => server.close());
  const send = async (path, token, payload) => {
    const response = await fetch('http://127.0.0.1:' + server.address().port + '/v1/' + path, {
      method: payload ? 'PUT' : 'GET',
      headers: token ? { Authorization: 'Bearer ' + token } : {},
      body: payload ? JSON.stringify(payload) : undefined,
    });
    return [response.status, await response.json()];
  };
  const first = { id: 'solar', version: 0, key: 'request-0000000001' };
  assert.equal((await send('selection'))[0], 401);
  assert.equal((await send('selection', 'test-tv', first))[0], 403);
  assert.equal((await send('exhibits/INVALID', 'test-mobile'))[0], 400);
  assert.equal((await send('exhibits/missing', 'test-mobile'))[0], 404);
  assert.equal((await send('exhibits/lunar', 'test-mobile'))[1].id, 'lunar');
  assert.equal((await send('selection', 'test-mobile', first))[1].version, 1);
  assert.equal((await send('selection', 'test-mobile', { ...first, key: 'request-0000000002' }))[0], 409);
  assert.equal((await send('selection', 'test-mobile', first))[1].version, 1);
  assert.equal((await send('selection', 'test-tv'))[1].exhibit.id, 'solar');
  now = 160;
  assert.deepEqual((await send('selection', 'test-tv'))[1], { version: 2, exhibit: null, updatedAt: null });
});
