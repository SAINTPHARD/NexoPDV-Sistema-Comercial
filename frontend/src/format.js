const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const decimal = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 })

export const moeda = value => brl.format(Number(value))
export const quantidade = value => decimal.format(Number(value))
const apiHost = (() => {
  try { return new URL(import.meta.env?.VITE_API_URL || 'http://localhost').hostname.toLowerCase() }
  catch { return 'localhost' }
})()
export const servidorAmbiente = ['localhost', '127.0.0.1', '::1'].includes(apiHost) ? 'Servidor local' : 'Servidor cloud'

export function dataHora(value) {
  if (!value) return '—'
  const texto = String(value)
  const utc = /(?:Z|[+-]\d{2}:?\d{2})$/i.test(texto) ? texto : texto + 'Z'
  return new Intl.DateTimeFormat('pt-BR', {
    dateStyle: 'short', timeStyle: 'short', timeZone: 'America/Sao_Paulo'
  }).format(new Date(utc))
}

export function mensagemErro(error, operacao) {
  if (error.status === 401 && operacao === 'login') return 'Usuário ou senha inválidos, ou conta inativa.'
  if ((error.status === 400 || error.status === 409) && error.mensagem) return error.mensagem
  if (error.status === 400) return 'Confira os dados informados.'
  if (error.status === 409) return 'A operação mudou. Atualize o caixa e tente novamente.'
  if (error.status === 403) return 'A solicitação foi recusada. Tente novamente.'
  return 'Não foi possível comunicar com o servidor local. Confira a conexão e tente novamente.'
}
