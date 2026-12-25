import assert from 'node:assert/strict'
import { test } from 'node:test'
import { moeda, quantidade, mensagemErro } from '../src/format.js'

test('formata preço em reais com centavos', () => {
  assert.equal(moeda(12.5).replace(/\s/g, ' '), 'R$ 12,50')
})
test('preserva três casas decimais do estoque pesável', () => {
  assert.equal(quantidade(1.125), '1,125')
})
test('não divulga se o usuário existe ao falhar o login', () => {
  assert.match(mensagemErro({status:401}, 'login'), /Usuário ou senha inválidos/)
})
test('explica falha de conexão sem mostrar detalhes internos', () => {
  assert.match(mensagemErro(new Error('segredo'), 'produtos'), /servidor local/)
  assert.doesNotMatch(mensagemErro(new Error('segredo'), 'produtos'), /segredo/)
})
