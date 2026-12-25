import React, { useState } from 'react'
import { moeda } from './format.js'
import { formasPagamento, lerCentavos, centavosApi, textoCentavos, montarTentativa } from './pagamento.js'

export function PainelPagamento({ carrinho, ocupado, disponivel, fechar, finalizar }) {
  const [forma, setForma] = useState('DINHEIRO')
  const total = centavosApi(carrinho.total)
  const [recebido, setRecebido] = useState(textoCentavos(total).replace('.', ','))
  const [confirmado, setConfirmado] = useState(false)
  const [erro, setErro] = useState('')
  const dinheiro = forma === 'DINHEIRO'
  const pago = dinheiro ? lerCentavos(recebido) : total
  const valido = pago != null && pago >= total && (dinheiro || confirmado)
  function enviar(e) {
    e.preventDefault()
    try { finalizar(montarTentativa(carrinho, forma, recebido, confirmado)) }
    catch (falha) { setErro(falha.message) }
  }
  return <form className="pagamento-form" onSubmit={enviar} aria-label="Pagamento da venda">
    <div className="pagamento-titulo"><h3>Receber pagamento</h3><button type="button" className="secundario" onClick={fechar} disabled={ocupado}>Voltar</button></div>
    <fieldset disabled={ocupado}>
      <legend>Forma de pagamento</legend>
      <div className="formas-pagamento">
        {formasPagamento.map(opcao => <label key={opcao.codigo} className={'opcao-pagamento ' + (forma === opcao.codigo ? 'selecionada' : '')}>
          <input type="radio" name="forma-pagamento" value={opcao.codigo} checked={forma === opcao.codigo}
            onChange={() => { setForma(opcao.codigo); setConfirmado(false); setErro('') }}/>
          <span>{opcao.label}</span>
        </label>)}
      </div>
    </fieldset>
    {dinheiro ? <div className="pagamento-valores">
      <label htmlFor="valor-recebido">Valor recebido (R$)</label>
      <input id="valor-recebido" value={recebido} onChange={e => setRecebido(e.target.value)} inputMode="decimal" maxLength={11} required autoFocus disabled={ocupado}/>
      <div className="troco"><span>Troco estimado</span><strong>{pago != null && pago >= total ? moeda((pago - total) / 100) : '—'}</strong></div>
      {pago != null && pago < total && <p className="aviso-pagamento">Recebimento insuficiente.</p>}
    </div> : <>
      <div className="troco"><span>Valor a receber</span><strong>{moeda(total / 100)}</strong></div>
      <label className="confirmar-externo"><input type="checkbox" checked={confirmado} onChange={e => setConfirmado(e.target.checked)} disabled={ocupado}/>
        <span>Confirmei o recebimento {forma === 'PIX' ? 'no aplicativo bancário via PIX' : 'na máquina de cartão'}.</span>
      </label>
      <p className="nota-pagamento">O Nexo registra o recebimento informado. Não inicia nem verifica pagamentos externos.</p>
    </>}
    {!disponivel && <p className="aviso-pagamento">Atualize o caixa ou volte para conferir o carrinho.</p>}
    {erro && <p className="erro" role="alert">{erro}</p>}
    <button className="principal confirmar-venda" type="submit" disabled={ocupado || !valido || !disponivel}>{ocupado ? 'Registrando…' : 'Confirmar venda'}</button>
  </form>
}

export function ResumoVenda({ venda, fechar, ocupado, bloqueada = false }) {
  return <section className="painel venda-confirmada" aria-label="Venda registrada" aria-live="polite">
    <div className="venda-confirmada-topo"><div><h2>{venda.status === 'CONCLUIDA' ? 'Venda registrada' : 'Registro localizado'} · #{venda.id}</h2>
      <p>{venda.formaPagamento} · Turno #{venda.caixaId} · {venda.operadorNome}</p></div>
      <button className="principal" onClick={fechar} disabled={ocupado || bloqueada}>{bloqueada ? 'Reconciliação necessária' : 'Nova venda'}</button>
    </div>
    <div className="resumo-pagamento">
      <div><span>Total registrado</span><strong>{moeda(venda.valorTotal)}</strong></div>
      <div><span>Valor recebido</span><strong>{moeda(venda.valorPago)}</strong></div>
      <div><span>Troco</span><strong>{moeda(venda.troco)}</strong></div>
    </div>
    <p className="nota-pagamento">Confirmação de registro comercial. Não é comprovante fiscal nem autorização PIX/cartão.</p>
  </section>
}
