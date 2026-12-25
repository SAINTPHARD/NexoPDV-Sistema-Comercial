const camposPayload = ['chave', 'caixaId', 'versao', 'formaPagamento', 'valorPago', 'recebimentoConfirmado']

export function payloadValido(payload) {
  return Boolean(payload
    && typeof payload.chave === 'string'
    && /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(payload.chave)
    && Number.isSafeInteger(payload.caixaId) && payload.caixaId > 0
    && Number.isSafeInteger(payload.versao) && payload.versao > 0
    && ['DINHEIRO', 'PIX', 'DEBITO', 'CREDITO'].includes(payload.formaPagamento)
    && typeof payload.valorPago === 'string' && /^[0-9]{1,8}\.[0-9]{2}$/.test(payload.valorPago)
    && payload.recebimentoConfirmado === true)
}

export function payloadsIguais(a, b) {
  return Boolean(a && b && camposPayload.every(campo => a[campo] === b[campo]))
}

export class EstadoLocalIncerto extends Error {
  constructor(chave, causa) {
    super('O servidor pode ter confirmado a venda, mas a fila local não foi atualizada.')
    this.name = 'EstadoLocalIncerto'
    this.chave = chave
    this.cause = causa
  }
}

export class ConflitoDeChaveLocal extends Error {
  constructor(chave) {
    super('Esta chave de finalização já está associada a outro payload local.')
    this.name = 'ConflitoDeChaveLocal'
    this.chave = chave
  }
}

export function validarReusoChave(existente, operadorId, payload) {
  if (existente.operadorId !== operadorId || !payloadsIguais(existente.payload, payload)) {
    throw new ConflitoDeChaveLocal(payload.chave)
  }
  return existente
}

export function estadoDaRespostaHttp(status, mensagem) {
  return {
    status: status >= 500 ? 'PENDENTE' : 'ERRO',
    httpStatus: status,
    mensagem,
    registradoEm: new Date().toISOString()
  }
}

/** Coordena confirmação, replay idempotente e remoção da fila com dependências substituíveis em testes. */
export function criarSincronizador({ listar, consultar, enviar, corresponde, remover, marcarErro }) {
  const trabalhos = new Map()

  return operadorId => {
    if (trabalhos.has(operadorId)) return trabalhos.get(operadorId)
    const trabalho = sincronizar(operadorId).finally(() => trabalhos.delete(operadorId))
    trabalhos.set(operadorId, trabalho)
    return trabalho
  }

  async function sincronizar(operadorId) {
    const fila = await listar(operadorId)
    const resultado = { aceitas: 0, erros: [] }
    for (const venda of fila) {
      if (!payloadValido(venda.payload) || venda.payload.chave !== venda.chave) {
        await registrarErro(venda, 409, 'A chave ou o payload local não corresponde ao contrato salvo.', resultado)
        continue
      }

      let confirmacao
      try {
        confirmacao = await consultar(venda.chave)
      } catch (erro) {
        if (erro.status !== 404) {
          await tratarErro(venda, erro, resultado)
          if (erro.status) break
          throw erro
        }
      }

      if (confirmacao) {
        if (!corresponde(confirmacao, venda.payload)) {
          await registrarErro(venda, 409, 'A chave confirma dados diferentes. Consulte o histórico e reconcilie antes de continuar.', resultado)
          continue
        }
        await removerConfirmada(venda)
        resultado.aceitas++
        continue
      }

      if (venda.status === 'ERRO' && [400, 409].includes(venda.httpStatus)) {
        resultado.erros.push({ chave: venda.chave, status: 'ERRO', httpStatus: venda.httpStatus,
          mensagem: venda.erro || venda.mensagem || 'Requer reconciliação manual.' })
        continue
      }

      try {
        confirmacao = await enviar(venda.payload)
      } catch (erro) {
        await tratarErro(venda, erro, resultado)
        if (erro.status) break
        throw erro
      }
      if (!corresponde(confirmacao, venda.payload)) {
        await registrarErro(venda, 409, 'A resposta do servidor não corresponde à tentativa salva. Consulte o histórico antes de continuar.', resultado)
        continue
      }
      await removerConfirmada(venda)
      resultado.aceitas++
    }
    return resultado
  }

  async function removerConfirmada(venda) {
    try { await remover(venda.chave) }
    catch (erro) { throw new EstadoLocalIncerto(venda.chave, erro) }
  }

  async function registrarErro(venda, status, mensagem, resultado, manterPendente = false) {
    const estado = estadoDaRespostaHttp(status, mensagem)
    if (manterPendente) estado.status = 'PENDENTE'
    await marcarErro(venda.chave, estado)
    resultado.erros.push({ chave: venda.chave, ...estado })
  }

  async function tratarErro(venda, erro, resultado) {
    if (!erro.status) return
    const mensagem = erro.mensagem || erro.message || 'Não foi possível confirmar o registro.'
    await registrarErro(venda, erro.status, mensagem, resultado, erro.status >= 500)
  }
}
