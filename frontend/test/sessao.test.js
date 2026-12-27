import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { api } from '../src/api.js'

test('sessão autenticada é consultada com cookies e sem cache', async t => {
  const usuario = { id: 1, login: 'teste', perfil: 'OPERADOR' }
  t.mock.method(globalThis, 'fetch', async (url, opts) => {
    assert.equal(url, '/api/v1/me')
    assert.equal(opts.credentials, 'include')
    assert.equal(opts.cache, 'no-store')
    assert.ok(opts.signal instanceof AbortSignal)
    return Response.json(usuario)
  })
  assert.deepEqual(await api.me(), usuario)
})

test('sessão ausente ou negada preserva resposta HTTP, sem autorizar acesso', async t => {
  for (const status of [401, 403]) {
    const mock = t.mock.method(globalThis, 'fetch', async () =>
      Response.json({ message: 'Acesso não autorizado' }, { status }))
    await assert.rejects(api.me(), e => e.status === status)
    mock.mock.restore()
  }
})

test('consulta de sessão é cancelada ao atingir o limite de 60 segundos', async t => {
  const controller = new AbortController()
  t.mock.method(AbortSignal, 'timeout', ms => {
    assert.equal(ms, 60_000)
    return controller.signal
  })
  t.mock.method(globalThis, 'fetch', (url, { signal }) => new Promise((resolve, reject) => {
    assert.equal(url, '/api/v1/me')
    signal.addEventListener('abort', () => reject(signal.reason), { once: true })
    queueMicrotask(() => controller.abort(new DOMException('Tempo esgotado', 'TimeoutError')))
  }))
  await assert.rejects(api.me(), e => e.name === 'TimeoutError')
})

test('mensagens iniciais do login preservam a codificação UTF-8', async () => {
  const fonte = await readFile(new URL('../src/main.jsx', import.meta.url), 'utf8')
  assert.ok(fonte.includes('Verificando a sessão…'))
  assert.ok(fonte.includes('Servidor indisponível'))
  assert.ok(fonte.includes('Sessão encerrada. Entre novamente.'))
  assert.doesNotMatch(fonte, /sessÃ|SessÃ|indisponÃ|execuÃ|â€¦/)
})
