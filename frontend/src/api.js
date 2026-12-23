export class ApiError extends Error {
  constructor(status, mensagem) {
    super(mensagem || 'HTTP ' + status)
    this.status = status
    this.mensagem = mensagem
  }
}

async function request(path, options = {}) {
  const response = await fetch('/api/v1' + path, {
    credentials: 'same-origin', cache: 'no-store', ...options
  })
  if (!response.ok) {
    let mensagem
    if (response.status === 400 || response.status === 409) {
      try {
        const erro = await response.json()
        if (typeof erro.message === 'string' && erro.message.length < 350) mensagem = erro.message
      } catch { /* Um erro não JSON recebe uma mensagem genérica na interface. */ }
    }
    throw new ApiError(response.status, mensagem)
  }
  return response.status === 204 ? null : response.json()
}

async function alterar(method, path, body, json = false) {
  const csrf = await request('/csrf')
  const headers = { [csrf.headerName]: csrf.token }
  if (json) headers['Content-Type'] = 'application/json'
  return request(path, { method, body: json ? JSON.stringify(body) : body, headers })
}

export const api = {
  me: () => request('/me'),
  login: (login, senha) => alterar('POST', '/login', new URLSearchParams({ username: login, password: senha })),
  logout: () => alterar('POST', '/logout'),
  produtos: (q, signal) => request('/produtos?' + new URLSearchParams({ q }), { signal }),
  caixa: () => request('/caixa'),
  carrinho: () => request('/carrinho'),
  resumoCaixa: turno => request(turno == null ? '/caixa/resumo' : '/caixa/' + encodeURIComponent(turno) + '/resumo'),
  movimentarCaixa: ({ caixaId, chave, tipo, valor, observacao }) =>
    alterar('POST', '/caixa/' + encodeURIComponent(caixaId) + '/movimentacoes', { chave, tipo, valor, observacao }, true),
  fecharCaixa: ({ caixaId, chave, versao, valorContado }) =>
    alterar('POST', '/caixa/' + encodeURIComponent(caixaId) + '/fechamento', { chave, versao, valorContado }, true),
  abrirCaixa: valorInicial => alterar('POST', '/caixa/abertura', { valorInicial }, true),
  adicionarItem: entrada => alterar('POST', '/carrinho/itens', entrada, true),
  removerItem: (numero, versao) => alterar('DELETE', '/carrinho/itens/' + encodeURIComponent(numero) + '?' + new URLSearchParams({ versao })),
  limparCarrinho: versao => alterar('DELETE', '/carrinho?' + new URLSearchParams({ versao })),
  finalizarVenda: dados => alterar('POST', '/vendas/finalizacao', dados, true),
  consultarVenda: chave => request('/vendas/finalizacao/' + encodeURIComponent(chave))
}
