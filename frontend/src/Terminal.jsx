import React, { useEffect, useRef, useState } from 'react'
import { api } from './api.js'
import { moeda, quantidade, mensagemErro } from './format.js'
import { PainelPagamento, ResumoVenda } from './PainelPagamento.jsx'
import { PainelCaixa } from './PainelCaixa.jsx'
import { lerOperacaoCaixa } from './caixa.js'
import { lerTentativa, gravarTentativa, apagarTentativa, confirmacaoCorresponde } from './pagamento.js'

export function Marca() {
  return <div className="marca"><span className="marca-icone" aria-hidden="true">N</span><div><strong>Nexo PDV</strong><small>Terminal web</small></div></div>
}

const formatData = value => value
  ? new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value))
  : '—'

export function Terminal({ usuario, sair, ocupado, erroSessao, sessaoEncerrada }) {
  const [caixa, setCaixa] = useState(null)
  const [carrinho, setCarrinho] = useState(null)
  const [fundo, setFundo] = useState('0,00')
  const [entrada, setEntrada] = useState('')
  const [busca, setBusca] = useState('')
  const [termo, setTermo] = useState('')
  const [versaoBusca, setVersaoBusca] = useState(0)
  const [produtos, setProdutos] = useState([])
  const [estadoBusca, setEstadoBusca] = useState('carregando')
  const [qtd, setQtd] = useState('1')
  const [erro, setErro] = useState('')
  const [trabalhando, setTrabalhando] = useState(false)
  const [operacaoIndisponivel, setOperacaoIndisponivel] = useState(false)
  const [pagamentoAberto, setPagamentoAberto] = useState(false)
  const [tentativa, setTentativa] = useState(() => lerTentativa(usuario.id))
  const [vendaConfirmada, setVendaConfirmada] = useState(null)
  const [pendenciaCaixa, setPendenciaCaixa] = useState(() => lerOperacaoCaixa(usuario.id))
  const [gestao, setGestao] = useState(() => Boolean(lerOperacaoCaixa(usuario.id)))
  const emOperacao = useRef(false)
  const scanner = useRef(null)
  const focoScanner = useRef(false)
  const catalogo = useRef(null)

  const aberto = caixa?.status === 'ABERTO'
  const carrinhoDesatualizado = Boolean(carrinho?.itens.length && !carrinho?.turnoValido)
  const turnoOperavel = Boolean(aberto && !operacaoIndisponivel && carrinho?.turnoValido && caixa.id === carrinho.caixaAtualId)
  const podeAdicionar = turnoOperavel && !tentativa && !vendaConfirmada && !pagamentoAberto && !gestao && !pendenciaCaixa
  const bloqueado = trabalhando || ocupado
  const itens = carrinho?.itens || []

  async function carregarOperacao() {
    const turno = await api.caixa()
    const rascunho = await api.carrinho()
    setCaixa(turno)
    setCarrinho(rascunho)
    setOperacaoIndisponivel(false)
  }

  function tratarErro(e) {
    if (e.status === 401) sessaoEncerrada()
    else setErro(mensagemErro(e, 'operacao'))
  }

  async function executar(acao, atualizarConflito = false) {
    if (emOperacao.current) return
    emOperacao.current = true
    setTrabalhando(true); setErro('')
    try { await acao() }
    catch (e) {
      tratarErro(e)
      if (atualizarConflito && e.status === 409) {
        try { await carregarOperacao() }
        catch (falha) {
          setOperacaoIndisponivel(true)
          if (falha.status === 401) sessaoEncerrada()
        }
      } else if (!e.status || e.status >= 500) setOperacaoIndisponivel(true)
    }
    finally { emOperacao.current = false; setTrabalhando(false) }
  }

  useEffect(() => {
    executar(async () => {
      await carregarOperacao()
      if (tentativa) await verificarTentativa(tentativa)
    })
  }, [])
  useEffect(() => {
    if (!trabalhando && podeAdicionar && focoScanner.current) {
      focoScanner.current = false
      scanner.current?.focus()
      scanner.current?.select()
    }
  }, [trabalhando, podeAdicionar])
  useEffect(() => {
    const controller = new AbortController()
    setEstadoBusca('carregando'); setProdutos([])
    api.produtos(termo, controller.signal)
      .then(dados => { if (!controller.signal.aborted) { setProdutos(dados); setEstadoBusca('pronto') } })
      .catch(e => {
        if (controller.signal.aborted) return
        if (e.status === 401) sessaoEncerrada()
        else setEstadoBusca('erro')
      })
    return () => controller.abort()
  }, [termo, versaoBusca])

  async function confirmarRegistro(venda, dados) {
    setVendaConfirmada(venda)
    setPagamentoAberto(false)
    apagarTentativa(usuario.id)
    setTentativa(null)
    setVersaoBusca(v => v + 1)
    if (!confirmacaoCorresponde(venda, dados)) {
      setErro('A chave já pertence a uma venda com outro pagamento. Confira os dados registrados; não cobre novamente.')
    }
    try { await carregarOperacao() }
    catch (e) {
      setOperacaoIndisponivel(true)
      if (e.status === 401) sessaoEncerrada()
      else setErro('Venda registrada. Atualize o caixa antes de iniciar outra venda.')
    }
  }

  async function verificarTentativa(dados) {
    try {
      const venda = await api.consultarVenda(dados.chave)
      await confirmarRegistro(venda, dados)
    } catch (e) {
      if (e.status === 404) {
        setErro('Confirmação ainda não localizada. Verifique novamente ou repita apenas o registro desta mesma tentativa. Não cobre o cliente outra vez.')
      } else throw e
    }
  }

  async function enviarTentativa(dados) {
    try {
      const venda = await api.finalizarVenda(dados)
      await confirmarRegistro(venda, dados)
    } catch (falha) {
      if (falha.status === 401) { sessaoEncerrada(); return }
      // Uma perda de resposta após o commit não significa que a venda falhou.
      try {
        const venda = await api.consultarVenda(dados.chave)
        await confirmarRegistro(venda, dados)
        return
      } catch (consulta) {
        if (consulta.status === 401) { sessaoEncerrada(); return }
        if (consulta.status === 404 && (falha.status === 400 || falha.status === 409)) {
          // Releia o rascunho sincronizado e a confirmação antes de liberar uma nova tentativa.
          try {
            await carregarOperacao()
            const venda = await api.consultarVenda(dados.chave)
            await confirmarRegistro(venda, dados)
            return
          } catch (reconsulta) {
            if (reconsulta.status === 401) { sessaoEncerrada(); return }
            if (reconsulta.status === 404) {
              apagarTentativa(usuario.id); setTentativa(null); setPagamentoAberto(false)
              setErro(mensagemErro(falha, 'operacao') + ' Venda não confirmada. Se já recebeu um pagamento externo, concilie-o antes de tentar outra venda.')
              return
            }
          }
        }
        setErro('Não foi possível determinar se a venda foi registrada. A tentativa foi preservada. Verifique ou repita o mesmo registro, sem cobrar o cliente novamente.')
      }
    }
  }

  function finalizar(dados) {
    if (!turnoOperavel || tentativa || bloqueado || emOperacao.current) return
    executar(async () => {
      try { gravarTentativa(usuario.id, dados) }
      catch { setErro('Não foi possível guardar a tentativa neste navegador. A venda não foi enviada.'); return }
      setTentativa(dados)
      setPagamentoAberto(false)
      await enviarTentativa(dados)
    })
  }

  function abrir(e) {
    e.preventDefault()
    focoScanner.current = true
    executar(async () => {
      setCaixa(await api.abrirCaixa(fundo.trim()))
      await carregarOperacao()
    }, true)
  }

  function adicionar(dados) {
    if (!podeAdicionar || bloqueado) return
    executar(async () => {
      setCarrinho(await api.adicionarItem({ caixaId: caixa.id, versao: carrinho.versao, ...dados }))
      if ('entrada' in dados) setEntrada('')
    }, true)
  }

  function bipar(e) {
    e.preventDefault()
    if (!entrada.trim()) return
    focoScanner.current = true
    adicionar({ entrada: entrada.trim() })
  }

  function remover(numero) {
    executar(async () => { setCarrinho(await api.removerItem(numero, carrinho.versao)) }, true)
  }

  function limparCarrinho() {
    if (!itens.length || !window.confirm('Descartar todos os itens deste carrinho? Nenhuma venda será registrada.')) return
    executar(async () => { setCarrinho(await api.limparCarrinho(carrinho.versao)) }, true)
  }

  function pesquisar(e) {
    e.preventDefault(); setTermo(busca.trim()); setVersaoBusca(v => v + 1)
  }

  function limparBusca() {
    setBusca(''); setTermo(''); setVersaoBusca(v => v + 1); catalogo.current?.focus()
  }

  function sairTerminal() {
    if (pendenciaCaixa && !window.confirm('Há uma operação de caixa pendente. A tentativa permanecerá nesta aba para o próximo login. Sair?')) return
    if (tentativa && !window.confirm('Há uma venda sem resposta confirmada. A tentativa permanecerá nesta aba para consulta no próximo login. Sair?')) return
    if (!tentativa && itens.length && !window.confirm('Sair e descartar o carrinho desta sessão? O caixa permanecerá aberto.')) return
    sair()
  }

  return <div className="app terminal">
    <aside className="sidebar">
      <Marca/>
      <div className="sidebar-grupo"><span className="sobrelinha">Operação</span>
        <button className={'nav-item ' + (!gestao ? 'nav-atual' : '')} aria-current={!gestao ? 'page' : undefined} disabled={bloqueado || !!pendenciaCaixa} onClick={() => setGestao(false)}>Frente de caixa</button>
        <button className={'nav-item ' + (gestao ? 'nav-atual' : '')} aria-current={gestao ? 'page' : undefined} disabled={bloqueado || !!tentativa || pagamentoAberto || !!vendaConfirmada} onClick={() => setGestao(true)}>Gestão do caixa</button>
      </div>
      <div className="sidebar-rodape"><span className="ponto"></span><span>Servidor local</span><small>Terminal web · 0.4.0</small></div>
    </aside>
    <main className="conteudo">
      <header className="topo"><div><p className="sobrelinha">Nexo / Operação</p><h1>{gestao ? "Gestão do turno" : "Frente de caixa"}</h1></div>
        <div className="usuario"><span className="avatar" aria-hidden="true">{usuario.nome?.trim().charAt(0).toUpperCase() || 'N'}</span><div><strong>{usuario.nome}</strong><small>{usuario.perfil === 'ADMIN' ? 'Administrador' : 'Operador'}</small></div>
          <button className="secundario" onClick={sairTerminal} disabled={bloqueado}>Sair</button>
        </div>
      </header>
      {erroSessao && <p role="alert" className="erro">{erroSessao}</p>}
      {erro && <p role="alert" className="erro terminal-erro">{erro}</p>}
      <section className="painel turno">
        <div className="turno-info">
          <div className={'indicador-caixa ' + (aberto ? 'aberto' : 'fechado')} aria-hidden="true"/>
          <div>
            <h2>{caixa ? (aberto ? 'Caixa aberto' : 'Caixa fechado') : 'Consultando caixa…'}</h2>
            <p>{aberto ? 'Turno #' + caixa.id + ' · Aberto em ' + formatData(caixa.dataAbertura) : 'Abra um turno para incluir itens no carrinho.'}</p>
          </div>
        </div>
        {aberto ? <div className="fundo-inicial"><small>Fundo inicial</small><strong>{moeda(caixa.valorInicial)}</strong></div>
          : caixa && <form className="form-abertura" onSubmit={abrir}>
            <label htmlFor="fundo">Fundo de troco (R$)</label>
            <div><input id="fundo" value={fundo} onChange={e => setFundo(e.target.value)} inputMode="decimal" required maxLength={14} disabled={bloqueado || operacaoIndisponivel || Boolean(tentativa) || gestao || Boolean(pendenciaCaixa)}/>
              <button className="principal" disabled={bloqueado || operacaoIndisponivel || Boolean(tentativa) || gestao || Boolean(pendenciaCaixa)}>Abrir caixa</button></div>
          </form>}
        <div className="turno-acoes"><button className="secundario" onClick={() => executar(carregarOperacao)} disabled={bloqueado}>Atualizar</button>
          {!gestao && <button className="secundario" onClick={() => setGestao(true)} disabled={bloqueado || !!tentativa || pagamentoAberto || !!vendaConfirmada}>Gestão do caixa</button>}</div>
      </section>
      {vendaConfirmada && <ResumoVenda venda={vendaConfirmada} ocupado={bloqueado} fechar={() => { focoScanner.current = true; setVendaConfirmada(null); setErro('') }}/>}
      {tentativa && <section className="painel tentativa-pendente" role="status">
        <h2>Confirmação de venda pendente</h2><p>Aguardando a confirmação da tentativa de {moeda(tentativa.valorPago)} ({tentativa.formaPagamento}). Não faça uma nova cobrança.</p>
        <div className="acoes-pendentes"><button className="secundario" disabled={bloqueado} onClick={() => executar(() => verificarTentativa(tentativa))}>Verificar confirmação</button>
          <button className="principal" disabled={bloqueado} onClick={() => executar(() => enviarTentativa(tentativa))}>Repetir registro</button></div>
      </section>}
      {operacaoIndisponivel && <p className="aviso" role="status">O estado do caixa precisa ser confirmado. Clique em Atualizar antes de continuar.</p>}
      {carrinhoDesatualizado && <p className="aviso" role="alert">Este carrinho pertence ao turno #{carrinho.caixaId}, que não está mais aberto. Descarte o rascunho para iniciar outro.</p>}
      {gestao && (!caixa || !carrinho) ? <p role="status">Consultando o turno…</p>
        : gestao ? <PainelCaixa usuario={usuario} caixa={caixa} itens={itens} pendente={pendenciaCaixa}
          setPendente={setPendenciaCaixa} ocupado={bloqueado} disponivel={!operacaoIndisponivel} executar={executar} atualizarTerminal={carregarOperacao}
          voltar={() => { setGestao(false); setErro('') }} setErro={setErro}/>
        : <>
      <form className="painel caixa-leitura" onSubmit={bipar}>
        <div><h2>Leitura de código de barras</h2><p>Digite ou escaneie o código e pressione Enter. Use 3*código para multiplicar.</p></div>
        <div className="campo-leitura"><label className="sr-only" htmlFor="entrada">Código de barras ou quantidade*código</label>
          <input id="entrada" ref={scanner} value={entrada} onChange={e => setEntrada(e.target.value)} maxLength={150} placeholder="Ex.: 3*7891234567890" disabled={!podeAdicionar || bloqueado} autoComplete="off" required/>
          <button className="principal" disabled={!podeAdicionar || bloqueado}>Adicionar item</button>
        </div>
      </form>
      <div className="terminal-grid">
        <section className="painel catalogo-pdv">
          <div className="painel-titulo"><div><h2>Produtos</h2><p>Selecione um produto ativo para o carrinho.</p></div></div>
          <form className="busca" onSubmit={pesquisar}><label className="sr-only" htmlFor="busca">Nome ou código de barras</label>
            <input id="busca" ref={catalogo} value={busca} onChange={e => setBusca(e.target.value)} placeholder="Descrição ou código" maxLength={150}/><button className="principal">Pesquisar</button><button type="button" className="secundario" onClick={limparBusca}>Limpar</button>
          </form>
          <div className="catalogo-controles"><div className="resumo" role="status">{estadoBusca === 'carregando' ? 'Buscando produtos…' : estadoBusca === 'erro' ? 'Consulta indisponível.' : produtos.length + ' resultado(s)' + (termo ? ' para “' + termo + '”' : '')}</div><label htmlFor="qtd-catalogo">Qtd. <input id="qtd-catalogo" value={qtd} onChange={e => setQtd(e.target.value)} inputMode="decimal" maxLength={14} disabled={!podeAdicionar || bloqueado}/></label></div>
          {estadoBusca === 'erro' ? <div className="vazio"><h3>Consulta indisponível</h3><button className="secundario" onClick={() => setVersaoBusca(v => v + 1)}>Tentar novamente</button></div>
            : estadoBusca === 'pronto' && produtos.length === 0 ? <div className="vazio"><h3>Nenhum produto encontrado</h3></div>
            : estadoBusca === 'pronto' && <div className="tabela-scroll"><table className="tabela-produtos"><thead><tr><th>Produto</th><th>Estoque</th><th className="numero">Preço</th><th><span className="sr-only">Adicionar</span></th></tr></thead><tbody>
              {produtos.map(p => <tr key={p.id}><td><strong className="produto">{p.descricao}</strong><small className="codigo">{p.codigoBarras || 'Sem código'} · {p.pesavel ? 'Peso' : 'Unidade'}</small></td><td className={Number(p.estoqueAtual) <= 0 ? 'sem-estoque' : ''}>{quantidade(p.estoqueAtual)}</td><td className="numero preco">{moeda(p.precoVenda)}</td><td><button className="secundario adicionar-produto" aria-label={'Adicionar ' + p.descricao} disabled={!podeAdicionar || bloqueado || Number(p.estoqueAtual) <= 0 || !qtd.trim()} onClick={() => adicionar({ produtoId: p.id, quantidade: qtd.trim() })}>+</button></td></tr>)}
            </tbody></table></div>}
          <footer className="painel-rodape">Até 50 produtos por consulta.</footer>
        </section>
        <section className="painel carrinho-pdv" aria-label="Carrinho de vendas">
          <div className="painel-titulo"><div><h2>Carrinho de vendas</h2><p>{itens.length} {itens.length === 1 ? 'linha' : 'linhas'} no cupom</p></div><button className="secundario" onClick={limparCarrinho} disabled={bloqueado || !itens.length || Boolean(tentativa) || pagamentoAberto || Boolean(vendaConfirmada)}>Limpar</button></div>
          {itens.length === 0 ? <div className="vazio carrinho-vazio"><h3>Nenhum item adicionado</h3><p>{aberto ? 'Escaneie um código ou selecione um produto.' : 'Aguardando abertura de caixa.'}</p></div> :
            <div className="tabela-scroll"><table className="tabela-carrinho"><thead><tr><th>Produto</th><th>Qtd.</th><th className="numero">Subtotal</th><th><span className="sr-only">Remover</span></th></tr></thead><tbody>
              {itens.map(item => <tr key={item.numero}><td><strong className="produto">{item.descricao}</strong><small className="codigo">{moeda(item.unitario)} un.</small></td><td>{quantidade(item.quantidade)}</td><td className="numero preco">{moeda(item.subtotal)}</td><td><button className="secundario remover-produto" aria-label={'Remover ' + item.descricao + ' da linha ' + item.numero} disabled={!podeAdicionar || bloqueado} onClick={() => remover(item.numero)}>×</button></td></tr>)}
            </tbody></table></div>}
          <footer className="total-carrinho"><span>Total do carrinho</span><strong aria-live="polite">{moeda(carrinho?.total ?? 0)}</strong>
            {!pagamentoAberto && <button type="button" className="principal receber-pagamento" disabled={!podeAdicionar || bloqueado || !itens.length} onClick={() => setPagamentoAberto(true)}>Receber pagamento</button>}
            <p>O estoque será atualizado somente após a confirmação da venda.</p>
          </footer>
          {pagamentoAberto && carrinho && <PainelPagamento key={carrinho.chaveFinalizacao + ':' + carrinho.versao}
            carrinho={carrinho} ocupado={bloqueado} disponivel={turnoOperavel} fechar={() => setPagamentoAberto(false)} finalizar={finalizar}/>}
        </section>
      </div></>}
    </main>
  </div>
}
