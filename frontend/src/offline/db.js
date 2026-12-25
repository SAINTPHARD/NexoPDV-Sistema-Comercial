import Dexie from 'dexie'
import { payloadValido, validarReusoChave } from './sincronizador.js'

export const db = new Dexie('nexo-pdv-offline')
db.version(1).stores({
  produtosCache: 'id, codigoBarras, descricao',
  vendasPendentes: 'chave, operadorId, status, criadoEm'
})

export async function guardarProdutosAtivos(produtos) {
  const ativos = (produtos || []).filter(produto => produto?.ativo !== false)
  if (ativos.length) await db.produtosCache.bulkPut(ativos)
}

export async function buscarProdutosCache(termo = '') {
  const busca = termo.trim().toLocaleLowerCase('pt-BR')
  const produtos = await db.produtosCache.toArray()
  return produtos.filter(produto => produto.ativo !== false && (!busca
    || String(produto.descricao || '').toLocaleLowerCase('pt-BR').includes(busca)
    || String(produto.codigoBarras || '').toLocaleLowerCase('pt-BR').includes(busca)))
}

export async function atualizarStatusProdutoCache(id, ativo) {
  if (ativo) {
    await db.produtosCache.update(id, { ativo: true })
  } else {
    await db.produtosCache.delete(id)
  }
}

export async function guardarVendaPendente(operadorId, payload) {
  if (!payloadValido(payload)) throw new TypeError('Payload de finalização inválido para a fila offline.')
  return db.transaction('rw', db.vendasPendentes, async () => {
    const existente = await db.vendasPendentes.get(payload.chave)
    if (existente) return validarReusoChave(existente, operadorId, payload)
    const venda = {
      chave: payload.chave,
      operadorId,
      payload: { ...payload },
      criadoEm: new Date().toISOString(),
      status: 'PENDENTE'
    }
    await db.vendasPendentes.add(venda)
    return venda
  })
}

export async function listarVendasPendentes(operadorId) {
  return db.vendasPendentes.where('operadorId').equals(operadorId).sortBy('criadoEm')
}

export async function marcarVendaComErro(chave, estado) {
  await db.vendasPendentes.update(chave, { ...estado, status: estado.status, erro: estado.mensagem })
}

export async function removerVendaPendente(chave) {
  await db.vendasPendentes.delete(chave)
}
