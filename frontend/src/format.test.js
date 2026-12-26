import test from 'node:test'
import assert from 'node:assert/strict'
import { dataHora } from './format.js'

test('interpreta timestamps sem offset do backend como UTC e mostra São Paulo', () => {
  const exibido = dataHora('2026-12-26T18:20:00')
  assert.match(exibido, /15:20/)
  assert.doesNotMatch(exibido, /18:20/)
})
