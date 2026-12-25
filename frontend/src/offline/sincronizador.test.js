import test from 'node:test'
import assert from 'node:assert/strict'
import {
  ConflitoDeChaveLocal,
  EstadoLocalIncerto,
  criarSincronizador,
  payloadValido,
  payloadsIguais,
  validarReusoChave
} from './sincronizador.js'

const tentativa = Object.freeze({
  chave: 'f28a4b40-e43e-43b2-b4d7-2f516dd00465',
  caixaId: 12,
  versao: 8,
  formaPagamento: 'PIX',
  valorPago: '15.20',
  recebimentoConfirmado: true
})
const confirmacao = { ...tentativa, formaPagamento: 'PIX', valorPago: '15.20' }

function ambiente({ consultar, enviar, remover = async () => {}, marcarErro = async () => {}, fila = [{ chave: tentativa.chave, payload: tentativa }] } = {}) {
  return criarSincronizador({
    listar: async () => fila,
    consultar: consultar || (async () => { const erro = new Error('não localizada'); erro.status = 404; throw erro }),
    enviar: enviar || (async () => confirmacao),
    corresponde: (venda, payload) => venda.chave === payload.chave
      && venda.caixaId === payload.caixaId && venda.versao === payload.versao
      && venda.formaPagamento === payload.formaPagamento && venda.valorPago === payload.valorPago,
    remover,
    marcarErro
  })
}

test('valida a UUID, versão e dados do payload idempotente', () => {
  assert.equal(payloadValido(tentativa), true)
  assert.equal(payloadValido({ ...tentativa, chave: 'outra-chave' }), false)
  assert.equal(payloadsIguais(tentativa, { ...tentativa, valorPago: '15.21' }), false)
  const registro = { chave: tentativa.chave, operadorId: 7, payload: tentativa }
  assert.equal(validarReusoChave(registro, 7, tentativa), registro)
  assert.throws(() => validarReusoChave(registro, 7, { ...tentativa, valorPago: '15.21' }), ConflitoDeChaveLocal)
})

test('se o POST perde a resposta, conserva a mesma chave e payload para replay', async () => {
  const enviada = []
  const marcada = []
  const falha = new TypeError('Failed to fetch')
  const sincronizar = ambiente({ enviar: async payload => { enviada.push(payload); throw falha }, marcarErro: async (...args) => marcada.push(args) })
  await assert.rejects(sincronizar(7), erro => erro === falha)
  assert.equal(enviada[0], tentativa)
  assert.deepEqual(marcada, [])
})

test('se o servidor já confirmou, consulta e remove a fila sem reenviar o POST', async () => {
  let posts = 0
  let removida
  const sincronizar = ambiente({ consultar: async () => confirmacao, enviar: async () => { posts++ }, remover: async chave => { removida = chave } })
  const resultado = await sincronizar(7)
  assert.equal(posts, 0)
  assert.equal(removida, tentativa.chave)
  assert.equal(resultado.aceitas, 1)
})

test('automatic/manual concorrentes compartilham a mesma sincronização', async () => {
  let consultas = 0
  let liberar
  const espera = new Promise(resolve => { liberar = resolve })
  const sincronizar = ambiente({ consultar: async () => { consultas++; await espera; return confirmacao } })
  const automatico = sincronizar(7)
  const manual = sincronizar(7)
  assert.equal(automatico, manual)
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(consultas, 1)
  liberar()
  await Promise.all([automatico, manual])
})

test('a fila sobrevive à recarga simulada e é repetida com a mesma tentativa', async () => {
  const fila = [{ chave: tentativa.chave, payload: { ...tentativa }, status: 'PENDENTE' }]
  const factory = () => ambiente({ fila, enviar: async payload => {
    assert.deepEqual(payload, tentativa)
    fila.splice(0, 1)
    return confirmacao
  } })
  const falha = new TypeError('Failed to fetch')
  await assert.rejects(ambiente({ fila, enviar: async () => { throw falha } })(7), erro => erro === falha)
  await factory()(7)
  assert.equal(fila.length, 0)
})

for (const status of [400, 401, 403, 409, 500, 503]) {
  test(`HTTP ${status} permanece reconciliável e não apaga a tentativa`, async () => {
    const estado = []
    const falha = Object.assign(new Error('Resposta HTTP'), { status })
    const sincronizar = ambiente({ enviar: async () => { throw falha }, marcarErro: async (...args) => estado.push(args) })
    const resultado = await sincronizar(7)
    assert.equal(resultado.aceitas, 0)
    assert.equal(estado[0][0], tentativa.chave)
    assert.equal(estado[0][1].status, status >= 500 ? 'PENDENTE' : 'ERRO')
  })
}

test('se o backend confirma mas apagar a fila falha, propaga estado incerto', async () => {
  const falhaLocal = new Error('IndexedDB indisponível')
  const sincronizar = ambiente({ consultar: async () => confirmacao, remover: async () => { throw falhaLocal } })
  await assert.rejects(sincronizar(7), erro => erro instanceof EstadoLocalIncerto && erro.chave === tentativa.chave)
})

test('não apaga a fila quando a confirmação contém dados diferentes', async () => {
  let removida = false
  const estados = []
  const sincronizar = ambiente({
    consultar: async () => ({ ...confirmacao, valorPago: '99.00' }),
    enviar: async () => assert.fail('não deve repetir uma chave conflitante'),
    remover: async () => { removida = true },
    marcarErro: async (...args) => estados.push(args)
  })
  const resultado = await sincronizar(7)
  assert.equal(removida, false)
  assert.equal(resultado.erros[0].httpStatus, 409)
  assert.equal(estados[0][1].status, 'ERRO')
})

test('não repete POST de erro 400/409; apenas consulta confirmação', async () => {
  for (const status of [400, 409]) {
    let posts = 0
    const fila = [{ chave: tentativa.chave, payload: tentativa, status: 'ERRO', httpStatus: status, erro: 'reconciliação' }]
    const sincronizar = ambiente({ fila, enviar: async () => { posts++; return confirmacao } })
    const resultado = await sincronizar(7)
    assert.equal(posts, 0)
    assert.equal(resultado.erros[0].httpStatus, status)
  }
})
