import React, { useEffect, useRef, useState } from 'react'
import { api } from './api.js'
import { moeda, mensagemErro } from './format.js'
import { centavosCaixa, diferencaContagem, montarMovimento, montarFechamento,
  guardarOperacaoCaixa, apagarOperacaoCaixa } from './caixa.js'

const dataHora = v => v ? new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(v)) : '—'
const formaLabel = { DINHEIRO: 'Dinheiro', PIX: 'PIX', 'CARTÃO DE DÉBITO': 'Débito', 'CARTÃO DE CRÉDITO': 'Crédito' }
const valorOuTraco = v => v == null ? '—' : moeda(v)

function LinhaValor({ label, valor, destaque = false }) {
  return <div className={destaque ? 'linha-valor destaque-valor' : 'linha-valor'}><span>{label}</span><strong>{valorOuTraco(valor)}</strong></div>
}

export function PainelCaixa({ usuario, caixa, itens, pendente, setPendente, ocupado, disponivel, executar, atualizarTerminal, voltar, setErro }) {
  const [resumo, setResumo] = useState(null)
  const [carregado, setCarregado] = useState(false)
  const [tipo, setTipo] = useState('SANGRIA')
  const [valor, setValor] = useState('')
  const [motivo, setMotivo] = useState('')
  const [contado, setContado] = useState('')
  const [confirmado, setConfirmado] = useState(false)
  const [registro, setRegistro] = useState('')
  const [aba, setAba] = useState('movimentos')
  const iniciou = useRef(false)

  const aberto = disponivel && resumo?.status === 'ABERTO' && caixa?.status === 'ABERTO' && resumo.caixaId === caixa.id
  const quantia = centavosCaixa(valor)
  const podeMovimentar = aberto && !pendente && !ocupado && quantia != null && quantia > 0
    && (tipo !== 'SANGRIA' || quantia <= Math.round(Number(resumo?.saldoPrevisto) * 100))
  const diferenca = diferencaContagem(contado, resumo?.saldoPrevisto)
  const podeFechar = aberto && !pendente && !ocupado && !itens.length && diferenca != null && confirmado

  async function consultar(turno) {
    try { setResumo(await api.resumoCaixa(turno)); setCarregado(true); setConfirmado(false); setContado('') }
    catch (e) {
      if (e.status === 404 && turno == null) { setResumo(null); setCarregado(true) } else throw e
    }
  }

  useEffect(() => {
    if (ocupado || iniciou.current) return
    iniciou.current = true
    executar(() => consultar(pendente?.caixaId ?? caixa?.id ?? null))
  }, [ocupado])

  async function enviar(dados) {
    try {
      const resposta = dados.tipoOperacao === 'movimento'
        ? await api.movimentarCaixa(dados) : await api.fecharCaixa(dados)
      apagarOperacaoCaixa(usuario.id); setPendente(null)
      if (dados.tipoOperacao === 'movimento') {
        setRegistro((resposta.tipo === 'SANGRIA' ? 'Sangria' : 'Suprimento') + ' #' + resposta.id + (resposta.tipo === 'SANGRIA' ? ' registrada: ' : ' registrado: ') + moeda(resposta.valor))
        setValor(''); setMotivo('')
        try { await consultar(dados.caixaId) }
        catch (e) { setResumo(null); setCarregado(false); if (e.status === 401) throw e; setErro('Movimentação registrada. Atualize o resumo antes de continuar.') }
      } else {
        setResumo(resposta); setConfirmado(false); setContado('')
        setRegistro('Turno #' + resposta.caixaId + ' fechado com sucesso.')
      }
      try { await atualizarTerminal() }
      catch (e) { if (e.status === 401) throw e; setResumo(null); setCarregado(false); setErro('Operação registrada. Atualize o caixa para continuar.') }
    } catch (e) {
      if (e.status === 401) throw e
      if (e.status === 400 || e.status === 409) {
        // Replays exatos são reconhecidos sob bloqueio; uma rejeição de negócio não grava a operação.
        apagarOperacaoCaixa(usuario.id); setPendente(null); setConfirmado(false)
        setRegistro('')
        try { await consultar(dados.caixaId); await atualizarTerminal() }
        catch (falha) { setResumo(null); setCarregado(false); if (falha.status === 401) throw falha }
        setErro(mensagemErro(e, 'operacao') + ' Confira o dinheiro físico e o extrato antes de tentar novamente.')
      } else {
        setErro('Resposta não confirmada. A tentativa foi preservada. Não movimente dinheiro novamente; repita apenas o registro.')
      }
    }
  }

  function processar(montar) {
    if (ocupado || pendente) return
    executar(async () => {
      let dados
      try { dados = montar(); guardarOperacaoCaixa(usuario.id, dados) }
      catch (e) { setErro(e.message || 'Não foi possível guardar a tentativa. Nada foi enviado.'); return }
      setRegistro(''); setPendente(dados)
      await enviar(dados)
    })
  }

  return <section className="gestao-caixa" aria-label="Gestão do caixa">
    <div className="gestao-topo"><div><h2>Gestão do caixa</h2><p>{resumo ? 'Turno #' + resumo.caixaId + ' · ' + (resumo.status === 'ABERTO' ? 'Aberto' : 'Fechado') : 'Movimentações e conferência física do turno'}</p></div>
      <div className="gestao-acoes"><button className="secundario" disabled={ocupado} onClick={() => executar(async () => { await atualizarTerminal(); await consultar(pendente?.caixaId ?? null) })}>Atualizar resumo</button>
        <button className="secundario" onClick={voltar} disabled={ocupado || !!pendente}>Voltar à frente de caixa</button></div></div>
    {registro && <p className="registro-caixa" role="status">{registro}</p>}
    {pendente && <div className="painel tentativa-pendente" role="status"><h3>Confirmação de caixa pendente</h3><p>Turno #{pendente.caixaId} · {pendente.tipoOperacao === 'movimento' ? pendente.tipo + ' · ' + moeda(pendente.valor.replace(',', '.')) : 'Fechamento · contado ' + moeda(pendente.valorContado.replace(',', '.'))}. Não repita a movimentação física.</p>
      <button className="principal" disabled={ocupado} onClick={() => executar(() => enviar(pendente))}>Repetir registro de caixa</button></div>}
    {!resumo ? <div className="painel vazio"><h3>{carregado ? 'Nenhum turno registrado' : 'Resumo não carregado'}</h3><p>{carregado ? 'Volte à frente de caixa para iniciar um turno.' : 'Consulte o resumo antes de operar.'}</p></div> : <>
      <div className="caixa-kpis">
        <div className="painel caixa-kpi"><span>Saldo {resumo.status === 'FECHADO' ? 'previsto no fechamento' : 'esperado em dinheiro'}</span><strong>{valorOuTraco(resumo.saldoPrevisto)}</strong><small>Fundo + dinheiro + entradas − saídas</small></div>
        <div className="painel caixa-kpi"><span>Total de vendas</span><strong>{moeda(resumo.totalVendas)}</strong><small>{resumo.quantidadeVendas} venda(s) concluída(s) · todas as formas</small></div>
        <div className="painel caixa-kpi"><span>Suprimentos</span><strong className="entrada-dinheiro">{moeda(resumo.totalSuprimentos)}</strong><small>Entradas físicas</small></div>
        <div className="painel caixa-kpi"><span>Sangrias</span><strong className="saida-dinheiro">{moeda(resumo.totalSangrias)}</strong><small>Retiradas físicas</small></div>
      </div>
      {resumo.status === 'FECHADO' && <div className="painel fechamento-confirmado">
        <div className="gestao-topo"><div><h3>Fechamento registrado</h3><p>{dataHora(resumo.dataFechamento)} · Operador #{resumo.operadorFechamentoId ?? '—'}</p></div></div>
        <div className="resumo-pagamento"><div><span>Saldo previsto</span><strong>{valorOuTraco(resumo.saldoPrevisto)}</strong></div><div><span>Dinheiro contado</span><strong>{valorOuTraco(resumo.valorContado)}</strong></div><div><span>Diferença (contado − previsto)</span><strong className={Number(resumo.diferenca) < 0 ? 'saida-dinheiro' : ''}>{valorOuTraco(resumo.diferenca)}</strong></div></div>
        <p className="nota-pagamento">{resumo.valorContado == null ? 'Turno legado sem contagem registrada.' : Number(resumo.diferenca) === 0 ? 'Caixa conciliado, sem divergência.' : 'Divergência registrada para conferência.'}</p>
      </div>}
      <div className={"gestao-grid" + (resumo.status === "FECHADO" ? " encerrado" : "")}>
        <section className="painel caixa-balanco">
          <div className="painel-titulo"><div><h3>Composição do saldo físico</h3><p>Apenas dinheiro entra na conferência.</p></div></div>
          <div className="linhas-valores">
            <LinhaValor label="Fundo inicial" valor={resumo.fundoInicial}/>
            <LinhaValor label="+ Vendas em dinheiro (líquido de troco)" valor={resumo.vendasDinheiro}/>
            <LinhaValor label="+ Suprimentos" valor={resumo.totalSuprimentos}/>
            <LinhaValor label="− Sangrias" valor={-Number(resumo.totalSangrias)}/>
            <LinhaValor label="Saldo previsto" valor={resumo.saldoPrevisto} destaque/>
          </div>
          <div className="painel-titulo"><div><h3>Vendas por forma de pagamento</h3><p>PIX e cartão não compõem o dinheiro físico.</p></div></div>
          <div className="linhas-valores">
            {Object.keys(formaLabel).map(forma => <LinhaValor key={forma} label={formaLabel[forma]} valor={resumo.pagamentos.find(p => p.forma === forma)?.total ?? 0}/>)}
            {resumo.pagamentos.filter(p => !(p.forma in formaLabel)).map(p => <LinhaValor key={p.forma} label={p.forma || 'Forma não informada'} valor={p.total}/>)}
          </div>
        </section>
        {resumo.status === 'ABERTO' && <section className="painel caixa-operacoes">
          <div className="abas-caixa" role="group" aria-label="Operação de caixa">
            <button className={aba === 'movimentos' ? 'aba-ativa' : ''} aria-pressed={aba === 'movimentos'} onClick={() => setAba('movimentos')} disabled={!!pendente}>Sangria / suprimento</button>
            <button className={aba === 'fechar' ? 'aba-ativa' : ''} aria-pressed={aba === 'fechar'} onClick={() => setAba('fechar')} disabled={!!pendente}>Fechamento</button>
          </div>
          {aba === 'movimentos' ? <form className="form-caixa" onSubmit={e => { e.preventDefault(); processar(() => montarMovimento(resumo, tipo, valor, motivo, crypto.randomUUID())) }}>
            <h3>Registrar movimentação</h3>
            <fieldset disabled={ocupado || !!pendente || !aberto}><legend>Tipo de movimentação</legend><div className="formas-pagamento">
              {[['SANGRIA','Sangria (retirada)'],['SUPRIMENTO','Suprimento (entrada)']].map(([codigo,label]) => <label className={'opcao-pagamento ' + (tipo === codigo ? 'selecionada' : '')} key={codigo}><input type="radio" name="tipo-movimento" value={codigo} checked={tipo === codigo} onChange={() => setTipo(codigo)}/>{label}</label>)}</div></fieldset>
            <label htmlFor="valor-movimento">Valor (R$)</label><input id="valor-movimento" inputMode="decimal" maxLength={13} placeholder="0,00" value={valor} onChange={e => setValor(e.target.value)} disabled={!aberto || ocupado || !!pendente} required/>
            <label htmlFor="motivo-movimento">Observação (opcional)</label><textarea id="motivo-movimento" maxLength={500} rows={3} value={motivo} onChange={e => setMotivo(e.target.value)} disabled={!aberto || ocupado || !!pendente} placeholder="Motivo da movimentação"/>
            {tipo === 'SANGRIA' && quantia != null && quantia > Math.round(Number(resumo.saldoPrevisto) * 100) && <p className="aviso-pagamento">O valor excede o saldo esperado em dinheiro.</p>}
            <button className="principal" disabled={!podeMovimentar}>Registrar {tipo === 'SANGRIA' ? 'sangria' : 'suprimento'}</button>
          </form> : <form className="form-caixa" onSubmit={e => { e.preventDefault(); processar(() => montarFechamento(resumo, contado, confirmado, crypto.randomUUID())) }}>
            <h3>Conferência física</h3><p>Conte somente o dinheiro da gaveta. O saldo previsto vem do servidor.</p>
            <label htmlFor="valor-contado">Valor efetivamente contado (R$)</label><input id="valor-contado" value={contado} inputMode="decimal" maxLength={13} placeholder="0,00" onChange={e => {setContado(e.target.value);setConfirmado(false);setErro('')}} disabled={!aberto || ocupado || !!pendente} required/>
            <div className="troco"><span>Diferença estimada</span><strong className={diferenca < 0 ? 'saida-dinheiro' : ''}>{valorOuTraco(diferenca)}</strong></div>
            {itens.length > 0 && <p className="aviso-pagamento">Finalize ou descarte o carrinho antes do fechamento.</p>}
            <label className="confirmar-externo"><input type="checkbox" checked={confirmado} onChange={e => setConfirmado(e.target.checked)} disabled={ocupado || !!pendente || !aberto || diferenca == null || !!itens.length}/><span>Conferi o dinheiro contado e a diferença. Confirmo o encerramento do turno.</span></label>
            <button className="principal" disabled={!podeFechar}>Confirmar fechamento</button>
            <p>Se houver alteração no turno durante a conferência, o servidor exige uma nova prévia.</p>
          </form>}
          {!aberto && <p className="aviso-pagamento caixa-aviso">Este não é mais o turno aberto. Atualize o resumo.</p>}
        </section>}
      </div>
      <section className="painel extrato-caixa">
        <div className="painel-titulo"><div><h3>Extrato de movimentações</h3><p>{resumo.movimentacoes.length} registro(s) · Turno #{resumo.caixaId}</p></div></div>
        {resumo.movimentacoes.length ? <div className="tabela-scroll"><table><thead><tr><th>Data e hora</th><th>Tipo</th><th>Observação</th><th>Operador</th><th className="numero">Valor</th></tr></thead><tbody>
          {resumo.movimentacoes.map(m => <tr key={m.id}><td>{dataHora(m.dataHora)}</td><td><span className={'tipo-caixa ' + (m.tipo === 'SANGRIA' ? 'retirada' : 'aporte')}>{m.tipo === 'SANGRIA' ? 'Sangria' : 'Suprimento'}</span></td><td className="motivo-caixa">{m.observacao || '—'}</td><td>#{m.operadorId ?? '—'}</td><td className={'numero ' + (m.tipo === 'SANGRIA' ? 'saida-dinheiro' : 'entrada-dinheiro')}>{moeda(m.tipo === 'SANGRIA' ? -Number(m.valor) : m.valor)}</td></tr>)}
        </tbody></table></div> : <p className="vazio">Nenhuma sangria ou suprimento registrado neste turno.</p>}
      </section>
    </>}
  </section>
}
