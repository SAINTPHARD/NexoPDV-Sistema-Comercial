import React, { useEffect, useRef, useState } from 'react'
import { api } from './api.js'
import { moeda, quantidade, mensagemErro } from './format.js'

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
  const emOperacao = useRef(false)
  const scanner = useRef(null)
  const focoScanner = useRef(false)
  const catalogo = useRef(null)

  const aberto = caixa?.status === 'ABERTO'
  const carrinhoDesatualizado = Boolean(carrinho?.itens.length && !carrinho?.turnoValido)
  const podeAdicionar = Boolean(aberto && !operacaoIndisponivel && carrinho?.turnoValido && caixa.id === carrinho.caixaAtualId)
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

  useEffect(() => { executar(carregarOperacao) }, [])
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
    if (itens.length && !window.confirm('Sair e descartar o carrinho desta sessão? O caixa permanecerá aberto.')) return
    sair()
  }

  return <div className="app terminal">
    <aside className="sidebar">
      <Marca/>
      <div className="sidebar-grupo"><span className="sobrelinha">Operação</span>
        <div className="nav-atual" aria-current="page"><span aria-hidden="true">▦</span> Frente de caixa</div>
      </div>
      <div className="sidebar-rodape"><span className="ponto"></span><span>Servidor local</span><small>Terminal web · 0.2.0</small></div>
    </aside>
    <main className="conteudo">
      <header className="topo"><div><p className="sobrelinha">Nexo / Operação</p><h1>Frente de caixa</h1></div>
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
            <div><input id="fundo" value={fundo} onChange={e => setFundo(e.target.value)} inputMode="decimal" required maxLength={14} disabled={bloqueado || operacaoIndisponivel}/>
              <button className="principal" disabled={bloqueado || operacaoIndisponivel}>Abrir caixa</button></div>
          </form>}
        <button className="secundario" onClick={() => executar(carregarOperacao)} disabled={bloqueado}>Atualizar</button>
      </section>
      {operacaoIndisponivel && <p className="aviso" role="status">O estado do caixa precisa ser confirmado. Clique em Atualizar antes de continuar.</p>}
      {carrinhoDesatualizado && <p className="aviso" role="alert">Este carrinho pertence ao turno #{carrinho.caixaId}, que não está mais aberto. Descarte o rascunho para iniciar outro.</p>}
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
          <div className="painel-titulo"><div><h2>Carrinho de vendas</h2><p>{itens.length} {itens.length === 1 ? 'linha' : 'linhas'} no cupom</p></div><button className="secundario" onClick={limparCarrinho} disabled={bloqueado || !itens.length}>Limpar</button></div>
          {itens.length === 0 ? <div className="vazio carrinho-vazio"><h3>Nenhum item adicionado</h3><p>{aberto ? 'Escaneie um código ou selecione um produto.' : 'Aguardando abertura de caixa.'}</p></div> :
            <div className="tabela-scroll"><table className="tabela-carrinho"><thead><tr><th>Produto</th><th>Qtd.</th><th className="numero">Subtotal</th><th><span className="sr-only">Remover</span></th></tr></thead><tbody>
              {itens.map(item => <tr key={item.numero}><td><strong className="produto">{item.descricao}</strong><small className="codigo">{moeda(item.unitario)} un.</small></td><td>{quantidade(item.quantidade)}</td><td className="numero preco">{moeda(item.subtotal)}</td><td><button className="secundario remover-produto" aria-label={'Remover ' + item.descricao + ' da linha ' + item.numero} disabled={!podeAdicionar || bloqueado} onClick={() => remover(item.numero)}>×</button></td></tr>)}
            </tbody></table></div>}
          <footer className="total-carrinho"><span>Total do carrinho</span><strong aria-live="polite">{moeda(carrinho?.total ?? 0)}</strong><p>Rascunho da sessão. Ainda não registra venda, pagamento ou baixa de estoque.</p></footer>
        </section>
      </div>
    </main>
  </div>
}
