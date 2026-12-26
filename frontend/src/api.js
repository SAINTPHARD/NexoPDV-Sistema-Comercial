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

function invalidarCatalogo() {
  if (typeof window !== 'undefined') window.dispatchEvent(new Event('nexo:catalogo-invalidado'))
}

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
  enviar: async payload => { const venda = await alterar('POST', '/vendas/finalizacao', payload, true); invalidarCatalogo(); return venda },
  corresponde: confirmacaoCorresponde,
  remover: removerVendaPendente,
  marcarErro: marcarVendaComErro
})

export const api = {
  me: () => request('/me'),
  login: (login, senha) => alterar('POST', '/login', new URLSearchParams({ username: login, password: senha })),
  logout: () => alterar('POST', '/logout'),
  produtos: async (q, signal, status = 'ATIVOS') => {
    const produtos = await request('/produtos?' + new URLSearchParams({ q, status }), { signal })
    if (status === 'ATIVOS') {
      try { await guardarProdutosAtivos(produtos) } catch { /* O catálogo online permanece disponível sem IndexedDB. */ }
    }
    return produtos
  },
  criarProduto: async produto => { const resposta = await alterar('POST', '/produtos', produto, true); invalidarCatalogo(); return resposta },
  atualizarProduto: async (id, produto) => { const resposta = await alterar('PUT', '/produtos/' + encodeURIComponent(id), produto, true); invalidarCatalogo(); return resposta },
  reporEstoqueProduto: async (id, quantidade) => { const resposta = await alterar('PATCH', '/produtos/' + encodeURIComponent(id) + '/estoque', { quantidade }, true); invalidarCatalogo(); return resposta },
  atualizarStatusProduto: async (id, ativo) => {
    const resultado = await alterar('PATCH', '/produtos/' + encodeURIComponent(id) + '/status', { ativo }, true)
    invalidarCatalogo()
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
  abrirCaixa: ({ chave, valorInicial }) => alterar('POST', '/caixa/abertura', { chave, valorInicial }, true),
  adicionarItem: entrada => alterar('POST', '/carrinho/itens', entrada, true),
  removerItem: (numero, versao) => alterar('DELETE', '/carrinho/itens/' + encodeURIComponent(numero) + '?' + new URLSearchParams({ versao })),
  limparCarrinho: versao => alterar('DELETE', '/carrinho?' + new URLSearchParams({ versao })),
  finalizarVenda: async dados => { const venda = await alterar('POST', '/vendas/finalizacao', dados, true); invalidarCatalogo(); return venda },
  sincronizarVendasPendentes: operadorId => sincronizarFila(operadorId),
  consultarVenda: async chave => { const venda = await request('/vendas/finalizacao/' + encodeURIComponent(chave)); if (venda.status === 'CONCLUIDA') invalidarCatalogo(); return venda },
  historicoVendas: filtros => {
    const parametros = new URLSearchParams()
    for (const [chave, valor] of Object.entries(filtros || {})) {
      if (valor !== undefined && valor !== null && String(valor).trim() !== '') parametros.set(chave, String(valor).trim())
    }
    const query = parametros.toString()
    return request('/vendas' + (query ? '?' + query : ''))
  },
  cancelarVenda: (id, motivo) => alterar('POST', '/vendas/' + encodeURIComponent(id) + '/cancelamento', { motivo }, true)
    .then(venda => { invalidarCatalogo(); return venda }),
  relatorioVendasCaixa: (inicio, fim) => request('/relatorios/vendas-caixa?' + new URLSearchParams({ inicio, fim }))
}
