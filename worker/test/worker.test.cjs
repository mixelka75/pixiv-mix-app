const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require('typescript');

const source = ts.transpileModule(fs.readFileSync(path.join(__dirname, '../src/index.ts'), 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const env = { PIXMIX_TOKEN: 'test-token', ALLOWED_ORIGIN: 'https://app.example' };
function harness(response = new Response('ok')) {
  const requests = [];
  const context = { exports: {}, URL, Request, Response, Headers, fetch: async (url, init) => {
    requests.push({ url, init });
    if (response instanceof Error) throw response;
    return response;
  } };
  vm.runInNewContext(source, context);
  return { worker: context.exports.default, requests };
}
function request(route, extra = {}) {
  return new Request('https://proxy.example' + route, {
    ...extra,
    headers: { Origin: env.ALLOWED_ORIGIN, 'X-Pixmix-Token': env.PIXMIX_TOKEN, ...extra.headers },
  });
}

test('missing token configuration fails closed while health stays available', async () => {
  const { worker, requests } = harness();
  assert.equal((await worker.fetch(request('/pixiv/ajax/test'), { ...env, PIXMIX_TOKEN: '' })).status, 503);
  assert.equal((await worker.fetch(request('/health'), { ...env, PIXMIX_TOKEN: '' })).status, 200);
  assert.equal(requests.length, 0);
});
test('wrong token and wrong origin never reach upstream', async () => {
  const { worker, requests } = harness();
  assert.equal((await worker.fetch(request('/pixiv/ajax/test', { headers: { 'X-Pixmix-Token': 'wrong' } }), env)).status, 403);
  const wrongOrigin = await worker.fetch(request('/pixiv/ajax/test', { headers: { Origin: 'https://evil.example' } }), env);
  assert.equal(wrongOrigin.status, 403);
  assert.equal(wrongOrigin.headers.get('Access-Control-Allow-Origin'), null);
  assert.equal(requests.length, 0);
});
test('preflight permits supported headers and rejects arbitrary headers and methods', async () => {
  const { worker, requests } = harness();
  const make = (method, headers) => request('/pixiv/ajax/test', { method: 'OPTIONS', headers: {
    'Access-Control-Request-Method': method, 'Access-Control-Request-Headers': headers,
  } });
  assert.equal((await worker.fetch(make('POST', 'x-csrf-token, x-pixmix-cookie'), env)).status, 204);
  assert.equal((await worker.fetch(make('DELETE', 'x-pixmix-token'), env)).status, 400);
  assert.equal((await worker.fetch(make('GET', 'authorization'), env)).status, 400);
  assert.equal(requests.length, 0);
});
test('Pixiv receives explicit session and CSRF but never proxy credentials or tracking headers', async () => {
  const { worker, requests } = harness();
  await worker.fetch(request('/pixiv/ajax/test?a=1', { headers: {
    'X-Pixmix-Cookie': 'PHPSESSID=123_test', Cookie: 'proxy-local=secret',
    'X-CSRF-Token': 'csrf-test', Authorization: 'Bearer secret', 'X-Forwarded-For': '127.0.0.1',
  } }), env);
  const { url, init } = requests[0];
  assert.equal(url, 'https://www.pixiv.net/ajax/test?a=1');
  assert.equal(init.redirect, 'manual');
  assert.equal(init.headers.get('Cookie'), 'PHPSESSID=123_test');
  assert.equal(init.headers.get('X-CSRF-Token'), 'csrf-test');
  for (const name of ['X-Pixmix-Token', 'X-Pixmix-Cookie', 'Authorization', 'Origin', 'X-Forwarded-For']) {
    assert.equal(init.headers.get(name), null);
  }
});
test('bookmark writes use the canonical Pixiv origin and retain form encoding', async () => {
  const { worker, requests } = harness();
  await worker.fetch(request('/pixiv/ajax/illusts/bookmarks/delete', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'X-CSRF-Token': 'csrf' },
    body: 'bookmark_id=42',
  }), env);
  const headers = requests[0].init.headers;
  assert.equal(headers.get('Origin'), 'https://www.pixiv.net');
  assert.equal(headers.get('Content-Type'), 'application/x-www-form-urlencoded');
  assert.equal(headers.get('X-CSRF-Token'), 'csrf');
});
test('images receive no session cookies or CSRF and reject writes', async () => {
  const { worker, requests } = harness();
  await worker.fetch(request('/img/test.jpg', { headers: { Cookie: 'PHPSESSID=test', 'X-Pixmix-Cookie': 'PHPSESSID=test', 'X-CSRF-Token': 'csrf' } }), env);
  for (const name of ['Cookie', 'X-Pixmix-Cookie', 'X-Pixmix-Token', 'X-CSRF-Token']) {
    assert.equal(requests[0].init.headers.get(name), null);
  }
  assert.equal((await worker.fetch(request('/img/test.jpg', { method: 'POST' }), env)).status, 405);
  assert.equal(requests.length, 1);
});
test('multiple upstream cookies survive individually, including Expires commas', async () => {
  const headers = new Headers();
  const cookies = ['PHPSESSID=123_test; Path=/; HttpOnly', 'lang=en; Expires=Wed, 21 Oct 2030 07:28:00 GMT; Path=/'];
  cookies.forEach((cookie) => headers.append('Set-Cookie', cookie));
  headers.set('Vary', 'Accept-Encoding');
  const { worker } = harness(new Response('ok', { headers }));
  const response = await worker.fetch(request('/pixiv/ajax/test'), env);
  assert.deepEqual(JSON.parse(response.headers.get('X-Pixmix-Set-Cookie')), cookies);
  assert.equal(response.headers.get('Set-Cookie'), null);
  assert.equal(response.headers.get('Cache-Control'), 'private, no-store');
  assert.match(response.headers.get('Vary'), /Accept-Encoding/);
});
test('image response cannot overwrite the Pixiv cookie store', async () => {
  const { worker } = harness(new Response('image', { headers: { 'Set-Cookie': 'PHPSESSID=attacker', 'X-Pixmix-Set-Cookie': 'PHPSESSID=attacker' } }));
  const response = await worker.fetch(request('/img/test.jpg'), env);
  assert.equal(response.headers.get('Set-Cookie'), null);
  assert.equal(response.headers.get('X-Pixmix-Set-Cookie'), null);
});
test('redirects stay inside proxy and external redirects cannot carry credentials', async () => {
  const local = harness(new Response(null, { status: 302, headers: { Location: '/ajax/next?x=1' } }));
  const localResponse = await local.worker.fetch(request('/pixiv/ajax/test'), env);
  assert.equal(localResponse.headers.get('Location'), 'https://proxy.example/pixiv/ajax/next?x=1');
  const external = harness(new Response(null, { status: 302, headers: { Location: 'https://evil.example' } }));
  const externalResponse = await external.worker.fetch(request('/pixiv/ajax/test'), env);
  assert.equal(externalResponse.headers.get('Location'), null);
});
test('upstream failure does not expose private error text', async () => {
  const { worker } = harness(new Error('secret connection details'));
  const response = await worker.fetch(request('/pixiv/ajax/test'), env);
  assert.equal(response.status, 502);
  assert.equal(await response.text(), 'upstream fetch failed');
});
