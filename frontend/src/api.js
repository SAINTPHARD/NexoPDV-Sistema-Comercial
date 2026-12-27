import {
  atualizarStatusProdutoCache,
  guardarProdutosAtivos,
  listarVendasPendentes,
  marcarVendaComErro,
  removerVendaPendente
} from './offline/db.js'
import { criarSincronizador } from './offline/sincronizador.js'
import { confirmacaoCorresponde } from './pagamento.js'

export class ApiError extends Error {
  constructor(status, mensagem) {
    super(mensagem || 'HTTP ' + status)
    this.status = status
    this.mensagem = mensagem
  }
}

export const falhaDeRede = erro => erro instanceof TypeError && !erro.status

const API_BASE_URL = (import.meta.env?.VITE_API_URL || '').replace(/\/$/, '')

async function request(path, options = {}) {
  const response = await fetch(API_BASE_URL + '/api/v1' + path, {
    credentials: 'include', cache: 'no-store', ...options
  })
  if (!response.ok) {
    let mensagem
    try {
      const erro = await response.json()
      if (typeof erro.message === 'string' && erro.message.length < 350) mensagem = erro.message
    } catch { /* Um erro não JSON recebe uma mensagem genérica na interface. */ }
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

const sincronizarFila = criarSincronizador({
  listar: listarVendasPendentes,
  consultar: chave => request('/vendas/finalizacao/' + encodeURIComponent(chave)),
  enviar: payload => alterar('POST', '/vendas/finalizacao', payload, true),
  corresponde: confirmacaoCorresponde,
  remover: removerVendaPendente,
  marcarErro: marcarVendaComErro
})

export const api = {
  me: () => request('/me', { signal: AbortSignal.timeout(60_000) }),
  login: (login, senha) => alterar('POST', '/login', new URLSearchParams({ username: login, password: senha })),
  logout: () => alterar('POST', '/logout'),
  produtos: async (q, signal, status = 'ATIVOS') => {
    const produtos = await request('/produtos?' + new URLSearchParams({ q, status }), { signal })
    if (status === 'ATIVOS') {
      try { await guardarProdutosAtivos(produtos) } catch { /* O catálogo online permanece disponível sem IndexedDB. */ }
    }
    return produtos
  },
  criarProduto: produto => alterar('POST', '/produtos', produto, true),
  atualizarProduto: (id, produto) => alterar('PUT', '/produtos/' + encodeURIComponent(id), produto, true),
  reporEstoqueProduto: (id, quantidade) => alterar('PATCH', '/produtos/' + encodeURIComponent(id) + '/estoque', { quantidade }, true),
  atualizarStatusProduto: async (id, ativo) => {
    const resultado = await alterar('PATCH', '/produtos/' + encodeURIComponent(id) + '/status', { ativo }, true)
    try { await atualizarStatusProdutoCache(id, ativo) } catch { /* A próxima consulta online atualiza o cache. */ }
    return resultado
  },
  caixa: () => request('/caixa'),
  carrinho: () => request('/carrinho'),
  resumoCaixa: turno => request(turno == null ? '/caixa/resumo' : '/caixa/' + encodeURIComponent(turno) + '/resumo'),
  movimentarCaixa: ({ caixaId, chave, tipo, valor, observacao }) =>
    alterar('POST', '/caixa/' + encodeURIComponent(caixaId) + '/movimentacoes', { chave, tipo, valor, observacao }, true),
  fecharCaixa: ({ caixaId, chave, versao, valorContado }) =>
    alterar('POST', '/caixa/' + encodeURIComponent(caixaId) + '/fechamento', { chave, versao, valorContado }, true),
  abrirCaixa: ({ chave, valorInicial }) => alterar('POST', '/caixa/abertura', { chave, valorInicial: String(valorInicial) }, true),
  adicionarItem: entrada => alterar('POST', '/carrinho/itens', entrada, true),
  removerItem: (numero, versao) => alterar('DELETE', '/carrinho/itens/' + encodeURIComponent(numero) + '?' + new URLSearchParams({ versao })),
  limparCarrinho: versao => alterar('DELETE', '/carrinho?' + new URLSearchParams({ versao })),
  finalizarVenda: dados => alterar('POST', '/vendas/finalizacao', dados, true),
  sincronizarVendasPendentes: operadorId => sincronizarFila(operadorId),
  consultarVenda: chave => request('/vendas/finalizacao/' + encodeURIComponent(chave)),
  historicoVendas: filtros => {
    const parametros = new URLSearchParams()
    for (const [chave, valor] of Object.entries(filtros || {})) {
      if (valor !== undefined && valor !== null && String(valor).trim() !== '') parametros.set(chave, String(valor).trim())
    }
    const query = parametros.toString()
    return request('/vendas' + (query ? '?' + query : ''))
  },
  relatorioVendasCaixa: (inicio, fim) => request('/relatorios/vendas-caixa?' + new URLSearchParams({ inicio, fim })),
  solicitarConta: dados => alterar('POST', '/usuarios/solicitacoes', dados, true),
  usuarios: () => request('/usuarios'),
  criarUsuario: dados => alterar('POST', '/usuarios', dados, true),
  atualizarStatusUsuario: (id, ativo) => alterar('PATCH', '/usuarios/' + encodeURIComponent(id) + '/status', { ativo }, true),
  aprovarSolicitacaoUsuario: (id, perfil) => alterar('PATCH', '/usuarios/' + encodeURIComponent(id) + '/aprovacao', { perfil }, true),
  recusarSolicitacaoUsuario: id => alterar('DELETE', '/usuarios/' + encodeURIComponent(id)),
  redefinirSenhaUsuario: (id, senhaTemporaria) => alterar('POST', '/usuarios/' + encodeURIComponent(id) + '/redefinir-senha', { senhaTemporaria }, true)
}
