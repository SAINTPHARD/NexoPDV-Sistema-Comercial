export const formasPagamento = [
  { codigo: 'DINHEIRO', label: 'Dinheiro', persistido: 'DINHEIRO' },
  { codigo: 'PIX', label: 'PIX', persistido: 'PIX' },
  { codigo: 'DEBITO', label: 'Cartão de débito', persistido: 'CARTÃO DE DÉBITO' },
  { codigo: 'CREDITO', label: 'Cartão de crédito', persistido: 'CARTÃO DE CRÉDITO' }
]

/** Quantias digitadas são convertidas para centavos inteiros; nada monetário é calculado com float. */
export function lerCentavos(texto) {
  if (typeof texto !== 'string' || !/^[0-9]{1,8}([.,][0-9]{1,2})?$/.test(texto.trim())) return null
  const [inteiro, decimal = ''] = texto.trim().replace(',', '.').split('.')
  return Number(inteiro) * 100 + Number(decimal.padEnd(2, '0'))
}

/** O total recebido do servidor tem duas casas decimais e cabe no intervalo seguro do JavaScript. */
export const centavosApi = valor => Math.round(Number(valor) * 100)
export const textoCentavos = centavos => Math.floor(centavos / 100) + '.' + String(centavos % 100).padStart(2, '0')

export function montarTentativa(carrinho, formaPagamento, recebido, confirmado) {
  const forma = formasPagamento.find(f => f.codigo === formaPagamento)
  if (!carrinho?.chaveFinalizacao || !carrinho?.turnoValido || !carrinho?.itens?.length || !forma) {
    throw new Error('Confira o turno e os itens do carrinho.')
  }
  const total = centavosApi(carrinho.total)
  const pago = formaPagamento === 'DINHEIRO' ? lerCentavos(recebido) : total
  if (pago == null || pago < total) throw new Error('Informe um valor recebido igual ou superior ao total.')
  if (formaPagamento !== 'DINHEIRO' && !confirmado) throw new Error('Confirme o recebimento externo antes de registrar.')
  return { chave: carrinho.chaveFinalizacao, caixaId: carrinho.caixaId, versao: carrinho.versao,
    formaPagamento, valorPago: textoCentavos(pago), recebimentoConfirmado: true }
}

export function confirmacaoCorresponde(venda, tentativa) {
  const forma = formasPagamento.find(f => f.codigo === tentativa.formaPagamento)
  return venda.chave === tentativa.chave && venda.caixaId === tentativa.caixaId
    && venda.versao === tentativa.versao && venda.formaPagamento === forma?.persistido
    && centavosApi(venda.valorPago) === lerCentavos(tentativa.valorPago)
}

const chaveLocal = operador => 'nexo.pdv.finalizacao.v1:' + operador
export function lerTentativa(operador) {
  try { return JSON.parse(sessionStorage.getItem(chaveLocal(operador)) || 'null') }
  catch { return null }
}
export function gravarTentativa(operador, tentativa) {
  sessionStorage.setItem(chaveLocal(operador), JSON.stringify(tentativa))
}
export function apagarTentativa(operador) {
  try { sessionStorage.removeItem(chaveLocal(operador)) } catch { /* A consulta do servidor continua disponível. */ }
}
