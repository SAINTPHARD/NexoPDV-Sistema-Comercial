import test from 'node:test'
import assert from 'node:assert/strict'
import { lerCentavos, textoCentavos, montarTentativa, confirmacaoCorresponde } from '../src/pagamento.js'

const carrinho = { chaveFinalizacao:'123', caixaId:3, versao:2, turnoValido:true, total:13.73, itens:[{}] }

test('converte valores monetários em centavos exatos e rejeita formatos inválidos', () => {
  assert.equal(lerCentavos('20,50'),2050)
  assert.equal(textoCentavos(1373),'13.73')
  for(const invalido of ['1.234,56','-1','1e2','0,001','100000000','']) assert.equal(lerCentavos(invalido),null)
})
test('dinheiro permite troco, rejeita valor insuficiente e preserva chave', () => {
  assert.throws(()=>montarTentativa(carrinho,'DINHEIRO','13,72',false))
  assert.deepEqual(montarTentativa(carrinho,'DINHEIRO','20,00',false),
    {chave:'123',caixaId:3,versao:2,formaPagamento:'DINHEIRO',valorPago:'20.00',recebimentoConfirmado:true})
})
test('PIX e cartões exigem confirmação explícita e registram o total exato', () => {
  for (const forma of ['PIX','DEBITO','CREDITO']) {
    assert.throws(()=>montarTentativa(carrinho,forma,'20',false))
    assert.equal(montarTentativa(carrinho,forma,'20',true).valorPago,'13.73')
  }
})
test('confirmação só corresponde à intenção com mesmos dados de turno, versão e pagamento', () => {
  const tentativa = montarTentativa(carrinho,'CREDITO','',true)
  const resposta = { chave:'123',caixaId:3,versao:2,formaPagamento:'CARTÃO DE CRÉDITO',valorPago:13.73 }
  assert.equal(confirmacaoCorresponde(resposta,tentativa),true)
  assert.equal(confirmacaoCorresponde({...resposta,valorPago:20},tentativa),false)
  assert.equal(confirmacaoCorresponde({...resposta,formaPagamento:'PIX'},tentativa),false)
})
