import test from 'node:test'
import assert from 'node:assert/strict'
import { api } from '../src/api.js'

test('abertura e carrinho usam JSON, token CSRF e versão da sessão', async () => {
  const original = globalThis.fetch
  const calls = []
  globalThis.fetch = async (path, opts) => {
    calls.push([path, opts])
    return new Response(JSON.stringify(path.endsWith('/csrf') ? { headerName: 'X-CSRF-TOKEN', token: 'teste' } : {}), { status: 200 })
  }
  try {
    await api.abrirCaixa({ chave: '6f196890-f980-476f-868f-056b5de7c86c', valorInicial: '12,50' })
    await api.adicionarItem({ caixaId: 5, versao: 0, entrada: '2*789' })
    await api.removerItem(2, 1)
    await api.limparCarrinho(2)
    assert.equal(calls.length, 8)
    assert.equal(calls[1][0], '/api/v1/caixa/abertura')
    assert.deepEqual(JSON.parse(calls[1][1].body), { chave: '6f196890-f980-476f-868f-056b5de7c86c', valorInicial: '12,50' })
    assert.equal(calls[1][1].headers['Content-Type'], 'application/json')
    assert.deepEqual(JSON.parse(calls[3][1].body), { caixaId: 5, versao: 0, entrada: '2*789' })
    assert.equal(calls[5][0], '/api/v1/carrinho/itens/2?versao=1')
    assert.equal(calls[5][1].method, 'DELETE')
    assert.equal(calls[7][0], '/api/v1/carrinho?versao=2')
    for (const i of [1, 3, 5, 7]) assert.equal(calls[i][1].headers['X-CSRF-TOKEN'], 'teste')
  } finally { globalThis.fetch = original }
})

test('conflito de turno mantém mensagem de negócio', async () => {
  const original = globalThis.fetch
  globalThis.fetch = async (path) => new Response(JSON.stringify(path.endsWith('/csrf')
    ? { headerName: 'X-CSRF-TOKEN', token: 'teste' } : { message: 'O turno mudou.' }), { status: path.endsWith('/csrf') ? 200 : 409 })
  try {
    await assert.rejects(api.adicionarItem({ caixaId: 5, versao: 0, entrada: '789' }),
      e => e.status === 409 && e.mensagem === 'O turno mudou.')
  } finally { globalThis.fetch = original }
})
