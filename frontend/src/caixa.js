/** Centavos exatos dentro da precisão NUMERIC(12,2) do caixa. */
export function centavosCaixa(texto) {
  if (typeof texto !== 'string' || !/^[0-9]{1,10}([.,][0-9]{1,2})?$/.test(texto.trim())) return null
  const [inteiro, decimal = ''] = texto.trim().replace(',', '.').split('.')
  return Number(inteiro) * 100 + Number(decimal.padEnd(2, '0'))
}
export function diferencaContagem(contado, previsto) {
  const centavos = centavosCaixa(contado)
  return centavos === null || previsto == null ? null : (centavos - Math.round(Number(previsto) * 100)) / 100
}
export function montarMovimento(resumo, tipo, valor, observacao, chave) {
  const quantia = centavosCaixa(valor)
  if (resumo?.status !== 'ABERTO' || !chave || !['SANGRIA', 'SUPRIMENTO'].includes(tipo) || quantia == null || quantia <= 0)
    throw new Error('Confira o turno, o tipo e o valor da movimentação.')
  if (tipo === 'SANGRIA' && quantia > Math.round(Number(resumo.saldoPrevisto) * 100))
    throw new Error('A sangria excede o saldo esperado em dinheiro.')
  if (observacao.trim().length > 500) throw new Error('Observação limitada a 500 caracteres.')
  return { tipoOperacao: 'movimento', caixaId: resumo.caixaId, chave, tipo, valor: valor.trim(), observacao: observacao.trim() }
}
export function montarFechamento(resumo, contado, confirmado, chave) {
  if (resumo?.status !== 'ABERTO' || !resumo.versao || !chave || centavosCaixa(contado) == null || !confirmado)
    throw new Error('Informe o valor contado e confirme a conferência.')
  return { tipoOperacao: 'fechamento', caixaId: resumo.caixaId, chave, versao: resumo.versao, valorContado: contado.trim() }
}
const chaveLocal = operador => 'nexo.pdv.caixa.v1:' + operador
export function lerOperacaoCaixa(operador) {
  try { return JSON.parse(sessionStorage.getItem(chaveLocal(operador)) || 'null') }
  catch { return null }
}
export function guardarOperacaoCaixa(operador, dados) {
  sessionStorage.setItem(chaveLocal(operador), JSON.stringify(dados))
}
export function apagarOperacaoCaixa(operador) {
  try { sessionStorage.removeItem(chaveLocal(operador)) } catch { /* Replay seguro no banco. */ }
}
