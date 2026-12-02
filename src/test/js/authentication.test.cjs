const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');

// Ejecutar el cliente HTTP real sin necesitar el mapa ni un navegador.
const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/app.js'), 'utf8');
const client = source.slice(0, source.indexOf('function pageHeader'));
function browser(fetch) {
  const values = new Map([
    ['rutalibre_token', 'expired'], ['rutalibre_refresh', 'old-refresh']
  ]);
  const context = vm.createContext({
    fetch, FormData: class {}, navigator: {}, document: { querySelector: () => ({}) },
    localStorage: {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, value), removeItem: key => values.delete(key)
    },
    logout: () => { values.clear(); }
  });
  vm.runInContext(client, context);
  return { context, values, api: (...args) => context.api(...args) };
}
const reply = (status, data) => ({ status, ok: status < 400, json: async () => data });
const tokens = { id: 'ana', name: 'Ana', token: 'new-jwt', refreshToken: 'new-refresh' };

test('renueva una sola vez para peticiones concurrentes y reintenta con el nuevo JWT', async () => {
  let renewals = 0;
  const app = browser(async (url, options) => {
    if (url === '/auth/refresh') {
      renewals++;
      assert.equal(options.headers.Authorization, undefined);
      assert.equal(JSON.parse(options.body).refreshToken, 'old-refresh');
      await new Promise(resolve => setImmediate(resolve));
      return reply(200, tokens);
    }
    return options.headers.Authorization === 'Bearer new-jwt' ? reply(200, { ok: true }) : reply(401);
  });
  const results = await Promise.all([app.api('/routes'), app.api('/motorbikes')]);
  assert.equal(renewals, 1);
  assert.equal(results.every(result => result.ok), true);
  assert.equal(app.values.get('rutalibre_refresh'), 'new-refresh');
});

test('refresh caducado elimina la sesión y no entra en un bucle', async () => {
  let calls = 0;
  const app = browser(async () => { calls++; return reply(401); });
  await assert.rejects(app.api('/routes'), /Inicia sesión/);
  assert.equal(calls, 2);
  assert.equal(app.values.size, 0);
});

test('un fallo temporal no elimina las credenciales de renovación', async () => {
  const app = browser(async url => reply(url === '/auth/refresh' ? 503 : 401));
  await assert.rejects(app.api('/routes'), /No se pudo renovar/);
  assert.equal(app.values.get('rutalibre_refresh'), 'old-refresh');
});

test('login incorrecto no intenta renovar ni sustituye otra sesión', async () => {
  let calls = 0;
  const app = browser(async () => { calls++; return reply(401); });
  await assert.rejects(app.api('/auth/login', { method: 'POST' }), /Correo o contraseña/);
  assert.equal(calls, 1);
  assert.equal(app.values.get('rutalibre_refresh'), 'old-refresh');
});

test('no restaura una sesión cerrada durante la renovación y revoca el resultado', async () => {
  let logoutToken;
  let app;
  app = browser(async (url, options) => {
    if (url === '/auth/refresh') {
      app.values.clear();
      return reply(200, tokens);
    }
    if (url === '/auth/logout') {
      logoutToken = JSON.parse(options.body).refreshToken;
      return reply(204);
    }
    return reply(401);
  });
  await assert.rejects(app.api('/routes'), /Inicia sesión/);
  assert.equal(app.values.size, 0);
  assert.equal(logoutToken, 'new-refresh');
});
