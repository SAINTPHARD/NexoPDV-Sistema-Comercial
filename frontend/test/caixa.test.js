import test from 'node:test'
import assert from 'node:assert/strict'
import { centavosCaixa, diferencaContagem, montarMovimento, montarFechamento } from '../src/caixa.js'

const turno = {status:'ABERTO', caixaId:2, saldoPrevisto:75.00, versao:'versao-do-servidor'}

test('valores monetários exatos com até 10 algarismos inteiros', () => {
  assert.equal(centavosCaixa('9999999999,99'),999999999999)
  assert.equal(centavosCaixa('0'),0)
  assert.equal(centavosCaixa('5,1'),510)
  for (const valor of ['-1','1,001','1.000,00','abc','10000000000','']) assert.equal(centavosCaixa(valor),null)
})
test('diferença negativa, positiva e zero usa centavos', () => {
  assert.equal(diferencaContagem('73',75),-2)
  assert.equal(diferencaContagem('75,00',75),0)
  assert.equal(diferencaContagem('75,01',75),0.01)
  assert.equal(diferencaContagem('',75),null)
})
test('sangria limitada ao saldo físico; suprimento positivo', () => {
  assert.throws(() => montarMovimento(turno,'SANGRIA','75,01','','chave'))
  assert.throws(() => montarMovimento(turno,'SUPRIMENTO','0','','chave'))
  assert.equal(montarMovimento(turno,'SANGRIA','75',' retirada ','chave').observacao,'retirada')
  assert.equal(montarMovimento(turno,'SUPRIMENTO','12,50','','chave').tipo,'SUPRIMENTO')
  assert.throws(() => montarMovimento({...turno,status:'FECHADO'},'SUPRIMENTO','1','','chave'))
})
test('fechamento exige conferência e envia somente contagem, revisão, ID e chave', () => {
  assert.throws(() => montarFechamento(turno,'75',false,'chave'))
  assert.throws(() => montarFechamento(turno,'-1',true,'chave'))
  assert.deepEqual(montarFechamento(turno,'0,00',true,'chave'),{ tipoOperacao:'fechamento', caixaId:2,chave:'chave', versao:'versao-do-servidor',valorContado:'0,00' })
})
