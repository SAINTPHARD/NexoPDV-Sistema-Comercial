import test from 'node:test'
import assert from 'node:assert/strict'
import { ApiError, falhaDeRede } from './api.js'

test('classifica falha de fetch como indisponibilidade de rede', () => {
  assert.equal(falhaDeRede(new TypeError('Failed to fetch')), true)
})

test('não trata respostas HTTP como falha offline', () => {
  for (const status of [400, 401, 403, 500]) {
    assert.equal(falhaDeRede(new ApiError(status, 'Falha HTTP')), false)
  }
})

test('não tenta enfileirar cancelamento de requisição', () => {
  const abortada = new DOMException('Cancelada', 'AbortError')
  assert.equal(falhaDeRede(abortada), false)
})
