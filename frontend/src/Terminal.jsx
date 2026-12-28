import React, { useEffect, useRef, useState } from 'react'
import { api, falhaDeRede } from './api.js'
import { moeda, quantidade, mensagemErro, dataHora, servidorAmbiente } from './format.js'
import { PainelPagamento, ResumoVenda } from './PainelPagamento.jsx'
import { PainelCaixa } from './PainelCaixa.jsx'
import { PainelProdutos } from './PainelProdutos.jsx'
import { PainelHistoricoVendas } from './PainelHistoricoVendas.jsx'
import { PainelRelatorios } from './PainelRelatorios.jsx'
import { PainelUsuarios } from './PainelUsuarios.jsx'
import { lerOperacaoCaixa, guardarOperacaoCaixa, apagarOperacaoCaixa } from './caixa.js'
import { lerTentativa, gravarTentativa, apagarTentativa, confirmacaoCorresponde } from './pagamento.js'
import { buscarProdutosCache, listarVendasPendentes, guardarVendaPendente, removerVendaPendente, marcarVendaComErro } from './offline/db.js'
import { EstadoLocalIncerto, estadoDaRespostaHttp } from './offline/sincronizador.js'

const PainelProdutosMemo = React.memo(PainelProdutos)
const PainelHistoricoMemo = React.memo(PainelHistoricoVendas)
const PainelRelatoriosMemo = React.memo(PainelRelatorios)

export function Marca() {
  return <div className="marca"><span className="marca-icone" aria-hidden="true">N</span><div><strong>Nexo PDV</strong><small>Terminal web</small></div></div>
}

const formatData = dataHora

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
  const [produtosAdmin, setProdutosAdmin] = useState(false)
  const [historicoVendas, setHistoricoVendas] = useState(false)
  const [relatorios, setRelatorios] = useState(false)
  const [usuariosAdmin, setUsuariosAdmin] = useState(false)
  const [online, setOnline] = useState(() => navigator.onLine)
  const [vendasPendentes, setVendasPendentes] = useState(null)
  const [filaOffline, setFilaOffline] = useState([])
  const [sincronizando, setSincronizando] = useState(false)
  const [mensagemOffline, setMensagemOffline] = useState('')
  const [catalogoOffline, setCatalogoOffline] = useState(false)
  const emOperacao = useRef(false)
  const scanner = useRef(null)
  const focoScanner = useRef(false)
  const catalogo = useRef(null)

  const aberto = caixa?.status === 'ABERTO'
  const nomeUsuario = usuario.nome?.trim() || usuario.login?.trim() || 'Usuário'
  const nomeOperadorCaixa = [
    caixa?.operadorAberturaNome,
    caixa?.nomeOperadorAbertura,
    caixa?.operadorNome
  ].find(nome => typeof nome === 'string' && nome.trim())?.trim() || nomeUsuario
  const carrinhoDesatualizado = Boolean(carrinho?.itens.length && !carrinho?.turnoValido)
  const turnoOperavel = Boolean(aberto && !operacaoIndisponivel && carrinho?.turnoValido && caixa.id === carrinho.caixaAtualId)
  const podeAdicionar = turnoOperavel && vendasPendentes === 0 && !tentativa && !vendaConfirmada && !pagamentoAberto && !gestao && !produtosAdmin && !historicoVendas && !relatorios && !pendenciaCaixa
  const bloqueado = trabalhando || ocupado
  const itens = carrinho?.itens || []
  const tentativaExigeReconciliação = filaOffline.some(venda => venda.chave === tentativa?.chave
    && venda.status === 'ERRO' && [400, 409].includes(venda.httpStatus))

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

  async function atualizarQuantidadePendente() {
    try {
      const fila = await listarVendasPendentes(usuario.id)
      setFilaOffline(fila)
      setVendasPendentes(fila.length)
      return true
    } catch {
      setVendasPendentes(null)
      setMensagemOffline('Não foi possível ler a fila local. Não inicie outra cobrança; mantenha esta sessão e os dados do navegador até a fila poder ser verificada.')
      return false
    }
  }

  async function sincronizarAgora() {
    if (!navigator.onLine || sincronizando) return
    setSincronizando(true)
    setMensagemOffline('')
    try {
      const resultado = await api.sincronizarVendasPendentes(usuario.id)
      setOnline(true)
      await atualizarQuantidadePendente()
      if (resultado.aceitas) {
        try { await carregarOperacao() } catch { /* A venda sincronizada permanece persistida no servidor. */ }
      }
      setMensagemOffline(resultado.erros.length
        ? `${resultado.aceitas} venda(s) confirmada(s); ${resultado.erros.length} permanece(m) na fila para conferência. Não faça nova cobrança desses valores.`
        : resultado.aceitas ? `${resultado.aceitas} venda(s) sincronizada(s) com o servidor.` : '')
      if (resultado.erros.some(item => item.httpStatus === 401)) sessaoEncerrada()
    } catch (falha) {
      if (!(falha instanceof EstadoLocalIncerto)) setOnline(false)
      await atualizarQuantidadePendente()
      setMensagemOffline(falha instanceof EstadoLocalIncerto
        ? 'O servidor pode ter confirmado a venda, mas o dispositivo não conseguiu atualizar a fila. Não repita pagamento nem remova os dados locais; tente sincronizar novamente para consultar a mesma chave.'
        : 'Não foi possível confirmar a sincronização. A venda continua na fila com a mesma chave e payload; tente novamente sem cobrar o cliente outra vez.')
    } finally {
      setSincronizando(false)
    }
  }

  useEffect(() => {
    atualizarQuantidadePendente().then(disponivel => {
      if (disponivel && navigator.onLine) sincronizarAgora()
    })
    const ficouOnline = () => { setOnline(true); sincronizarAgora() }
    const ficouOffline = () => setOnline(false)
    window.addEventListener('online', ficouOnline)
    window.addEventListener('offline', ficouOffline)
    return () => {
      window.removeEventListener('online', ficouOnline)
      window.removeEventListener('offline', ficouOffline)
    }
  }, [usuario.id])
  useEffect(() => {
    const invalidado = () => setVersaoBusca(v => v + 1)
    window.addEventListener('nexo:catalogo-invalidado', invalidado)
    return () => window.removeEventListener('nexo:catalogo-invalidado', invalidado)
  }, [])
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
    setCatalogoOffline(false)
    api.produtos(termo, controller.signal)
      .then(dados => { if (!controller.signal.aborted) { setProdutos(dados); setEstadoBusca('pronto'); setCatalogoOffline(false); setOnline(true) } })
      .catch(e => {
        if (controller.signal.aborted) return
        if (e.status === 401) sessaoEncerrada()
        if (falhaDeRede(e)) {
          setOnline(false)
          buscarProdutosCache(termo).then(dados => {
            if (!controller.signal.aborted) {
              setProdutos(dados); setEstadoBusca('pronto'); setCatalogoOffline(true)
            }
          }).catch(() => { if (!controller.signal.aborted) setEstadoBusca('erro') })
        } else if (e.status !== 401) setEstadoBusca('erro')
      })
    return () => controller.abort()
  }, [termo, versaoBusca])

  async function confirmarRegistro(venda, dados) {
    if (!confirmacaoCorresponde(venda, dados)) {
      setVendaConfirmada(venda)
      setPagamentoAberto(false)
      setErro('A chave consultada confirma dados diferentes desta tentativa. Não faça nova cobrança. Confira a venda no histórico e peça reconciliação administrativa; a tentativa original foi preservada.')
      return
    }
    setVendaConfirmada(venda)
    setPagamentoAberto(false)
    apagarTentativa(usuario.id)
    setTentativa(null)
    try { await removerVendaPendente(dados.chave) }
    catch {
      setMensagemOffline('A venda foi confirmada pelo servidor, mas a fila local não pôde ser removida. Não cobre novamente; tente sincronizar a mesma chave para concluir a limpeza.')
    }
    await atualizarQuantidadePendente()
    setVersaoBusca(v => v + 1)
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
    try { await guardarVendaPendente(usuario.id, dados) }
    catch {
      setErro('A chave ou o payload não corresponde à tentativa persistida. Nenhuma nova requisição foi enviada; não cobre novamente e peça reconciliação.')
      return
    }
    try {
      const venda = await api.finalizarVenda(dados)
      await confirmarRegistro(venda, dados)
    } catch (falha) {
      if (falha.status) {
        try {
          await marcarVendaComErro(dados.chave, estadoDaRespostaHttp(falha.status, falha.mensagem || falha.message))
          await atualizarQuantidadePendente()
        } catch { /* A fila original permanece e não libera uma nova cobrança. */ }
      }
      if (falha.status === 401) { sessaoEncerrada(); return }
      if (falhaDeRede(falha)) {
        try {
          await guardarVendaPendente(usuario.id, dados)
          apagarTentativa(usuario.id)
          setTentativa(null)
          setPagamentoAberto(false)
          setOnline(false)
          await atualizarQuantidadePendente()
          setMensagemOffline('Venda registrada localmente e aguardando sincronização. Mantenha esta chave até a confirmação do servidor; não registre outra venda com este carrinho.')
          return
        } catch {
          setErro('A rede caiu e não foi possível guardar a venda neste dispositivo. Mantenha esta tela aberta e repita somente o registro com a mesma chave; não cobre novamente.')
          return
        }
      }
      // Uma perda de resposta após o commit não significa que a venda falhou.
      try {
        const venda = await api.consultarVenda(dados.chave)
        await confirmarRegistro(venda, dados)
        return
      } catch (consulta) {
        if (consulta.status === 401) { sessaoEncerrada(); return }
        if (consulta.status === 404 && (falha.status === 400 || falha.status === 409)) {
          setErro(mensagemErro(falha, 'operacao') + ' A confirmação não foi localizada agora, mas a tentativa foi preservada. Não faça nova cobrança nem gere outra chave; verifique novamente ou peça reconciliação administrativa.')
          return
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
      try {
        await guardarVendaPendente(usuario.id, dados)
        if (!await atualizarQuantidadePendente()) {
          setTentativa(dados)
          setErro('A tentativa foi gravada, mas a fila local não pôde ser lida. Nenhuma requisição foi enviada; não cobre novamente e mantenha os dados para reconciliação.')
          return
        }
      } catch (falha) {
        setTentativa(dados)
        setErro(falha.name === 'ConflitoDeChaveLocal'
          ? 'A chave já está associada a outro payload local. Nenhuma nova requisição foi enviada. Não cobre novamente; mantenha os dados e peça reconciliação.'
          : 'Não foi possível persistir a tentativa no IndexedDB. Nenhuma requisição foi enviada. Mantenha esta aba aberta e não cobre novamente até reconciliar o pagamento.')
        return
      }
      setTentativa(dados)
      setPagamentoAberto(false)
      await enviarTentativa(dados)
    })
  }

  function abrir(e) {
    e.preventDefault()
    focoScanner.current = true
    executar(async () => {
      const dados = { tipoOperacao: 'abertura', chave: crypto.randomUUID(), valorInicial: fundo.trim() }
      guardarOperacaoCaixa(usuario.id, dados)
      setPendenciaCaixa(dados)
      await repetirAbertura(dados)
    }, true)
  }

  async function repetirAbertura(dados) {
    try {
      await api.abrirCaixa(dados)
    } catch (e) {
      if (e.status === 400) {
        apagarOperacaoCaixa(usuario.id)
        setPendenciaCaixa(null)
      }
      throw e
    }
    apagarOperacaoCaixa(usuario.id)
    setPendenciaCaixa(null)
    await carregarOperacao()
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
        <button className={'nav-item ' + (!gestao && !produtosAdmin && !historicoVendas && !relatorios && !usuariosAdmin ? 'nav-atual' : '')} aria-current={!gestao && !produtosAdmin && !historicoVendas && !relatorios && !usuariosAdmin ? 'page' : undefined} disabled={bloqueado || !!pendenciaCaixa} onClick={() => { setGestao(false); setProdutosAdmin(false); setHistoricoVendas(false); setRelatorios(false); setUsuariosAdmin(false) }}>Frente de caixa</button>
        <button className={'nav-item ' + (gestao ? 'nav-atual' : '')} aria-current={gestao ? 'page' : undefined} disabled={bloqueado || !!tentativa || pagamentoAberto || !!vendaConfirmada} onClick={() => { setGestao(true); setProdutosAdmin(false); setHistoricoVendas(false); setRelatorios(false); setUsuariosAdmin(false) }}>Gestão do caixa</button>
        <button className={'nav-item ' + (historicoVendas ? 'nav-atual' : '')} aria-current={historicoVendas ? 'page' : undefined} disabled={bloqueado} onClick={() => { setGestao(false); setProdutosAdmin(false); setHistoricoVendas(true); setRelatorios(false); setUsuariosAdmin(false); setErro('') }}>Histórico de vendas</button>
        <button className={'nav-item ' + (relatorios ? 'nav-atual' : '')} aria-current={relatorios ? 'page' : undefined} disabled={bloqueado} onClick={() => { setGestao(false); setProdutosAdmin(false); setHistoricoVendas(false); setRelatorios(true); setUsuariosAdmin(false); setErro('') }}>Relatórios</button>
      </div>
      {usuario.perfil === 'ADMIN' && <div className="sidebar-grupo"><span className="sobrelinha">Administração</span>
        <button className={'nav-item ' + (produtosAdmin ? 'nav-atual' : '')} aria-current={produtosAdmin ? 'page' : undefined} disabled={bloqueado || !!tentativa || pagamentoAberto || !!vendaConfirmada || !!pendenciaCaixa} onClick={() => { setGestao(false); setProdutosAdmin(true); setHistoricoVendas(false); setRelatorios(false); setErro('') }}>Produtos</button>
        <button className={'nav-item ' + (usuariosAdmin ? 'nav-atual' : '')} aria-current={usuariosAdmin ? 'page' : undefined} disabled={bloqueado} onClick={() => { setGestao(false); setProdutosAdmin(false); setHistoricoVendas(false); setRelatorios(false); setUsuariosAdmin(true); setErro('') }}>Usuários</button>
      </div>}
      <div className="sidebar-rodape"><span className="ponto"></span><span>{servidorAmbiente}</span><small>Terminal web · 0.6.0</small></div>
    </aside>
    <main className="conteudo">
      <header className="topo"><div><p className="sobrelinha">Nexo / {produtosAdmin || usuariosAdmin ? 'Administração' : historicoVendas || relatorios ? 'Consultas' : 'Operação'}</p><h1>{usuariosAdmin ? 'Usuários' : produtosAdmin ? 'Produtos' : historicoVendas ? 'Histórico de vendas' : relatorios ? 'Relatórios' : gestao ? "Gestão do turno" : "Frente de caixa"}</h1></div>
        <div className="usuario"><div className={'status-rede ' + (online ? 'status-online' : 'status-offline')} role="status"><span aria-hidden="true"/>{online ? 'Online' : 'Offline'}{vendasPendentes > 0 ? ` · ${vendasPendentes} pendente(s)` : ''}<button type="button" className="secundario" disabled={!navigator.onLine || sincronizando || !vendasPendentes} onClick={sincronizarAgora}>{sincronizando ? 'Sincronizando…' : 'Sincronizar agora'}</button></div><span className="avatar" aria-hidden="true">{nomeUsuario.charAt(0).toUpperCase()}</span><div className="usuario-identidade"><strong>{nomeUsuario}</strong><small>{usuario.perfil === 'ADMIN' ? 'Administrador' : 'Operador'}</small></div>
          <button className="secundario" onClick={sairTerminal} disabled={bloqueado}>Sair</button>
        </div>
      </header>
      {mensagemOffline && <p className="aviso-offline" role="status">{mensagemOffline}</p>}
      {erroSessao && <p role="alert" className="erro">{erroSessao}</p>}
      {erro && <p role="alert" className="erro terminal-erro">{erro}</p>}
      {!produtosAdmin && !usuariosAdmin && !historicoVendas && !relatorios && <section className="painel turno">
        <div className="turno-info">
          <div className={'indicador-caixa ' + (aberto ? 'aberto' : 'fechado')} aria-hidden="true"/>
          <div>
            <h2>{caixa ? (aberto ? 'Caixa aberto' : 'Caixa fechado') : 'Consultando caixa…'}</h2>
            <p>{aberto ? <>Turno #{caixa.id} · Aberto em {formatData(caixa.dataAbertura)} · <strong className="turno-operador">Operador: {nomeOperadorCaixa}</strong></> : 'Abra um turno para incluir itens no carrinho.'}</p>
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
      </section>}
      {pendenciaCaixa?.tipoOperacao === 'abertura' && <section className="painel tentativa-pendente" role="status">
        <h2>Confirmação de abertura do caixa pendente</h2>
        <p>A mesma chave será reutilizada para consultar o resultado sem criar outra abertura.</p>
        <button className="principal" type="button" disabled={bloqueado || !navigator.onLine} onClick={() => executar(() => repetirAbertura(pendenciaCaixa), true)}>Verificar ou repetir abertura</button>
      </section>}
      {vendaConfirmada && <ResumoVenda venda={vendaConfirmada} ocupado={bloqueado} bloqueada={Boolean(tentativa)} fechar={() => { focoScanner.current = true; setVendaConfirmada(null); setErro('') }}/>}
      {tentativa && <section className="painel tentativa-pendente" role="status">
        <h2>Confirmação de venda pendente</h2><p>Aguardando a confirmação da tentativa de {moeda(tentativa.valorPago)} ({tentativa.formaPagamento}). Não faça uma nova cobrança.</p>
        {tentativaExigeReconciliação && <p>O servidor rejeitou esta tentativa. A consulta ainda pode localizar uma confirmação; o reenvio está bloqueado. Confira o histórico antes de qualquer nova cobrança.</p>}
        <div className="acoes-pendentes"><button className="secundario" disabled={bloqueado} onClick={() => executar(() => verificarTentativa(tentativa))}>Verificar confirmação</button>
          <button className="principal" disabled={bloqueado || vendasPendentes === null || tentativaExigeReconciliação} onClick={() => executar(() => enviarTentativa(tentativa))}>{tentativaExigeReconciliação ? 'Reconciliação necessária' : 'Repetir registro'}</button></div>
      </section>}
      {filaOffline.length > 0 && <section className="painel fila-offline" aria-label="Vendas offline pendentes">
        <div className="painel-titulo"><div><h2>Vendas aguardando confirmação</h2><p>A chave e o payload originais são mantidos para reconciliação idempotente.</p></div></div>
        <ul>{filaOffline.map(venda => <li key={venda.chave}><strong>{venda.status === 'ERRO' ? 'Requer conferência' : 'Pendente de confirmação'}</strong><span>{moeda(venda.payload.valorPago)} · {venda.payload.formaPagamento} · {dataHora(venda.criadoEm)}</span><small>Chave {venda.chave}</small>{venda.erro && <p>HTTP {venda.httpStatus || '—'}: {venda.erro}. Não faça outra cobrança deste pagamento.</p>}</li>)}</ul>
      </section>}
      {operacaoIndisponivel && <p className="aviso" role="status">O estado do caixa precisa ser confirmado. Clique em Atualizar antes de continuar.</p>}
      {carrinhoDesatualizado && <p className="aviso" role="alert">Este carrinho pertence ao turno #{carrinho.caixaId}, que não está mais aberto. Descarte o rascunho para iniciar outro.</p>}
      {usuariosAdmin ? <PainelUsuarios usuario={usuario} sessaoEncerrada={sessaoEncerrada}/>
        : produtosAdmin ? <PainelProdutosMemo ocupado={bloqueado} sessaoEncerrada={sessaoEncerrada}/>
        : historicoVendas ? <PainelHistoricoMemo usuario={usuario} sessaoEncerrada={sessaoEncerrada}/>
        : relatorios ? <PainelRelatoriosMemo sessaoEncerrada={sessaoEncerrada}/>
        : gestao && (!caixa || !carrinho) ? <p role="status">Consultando o turno…</p>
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
          {catalogoOffline && <p className="catalogo-aviso-offline" role="status">Catálogo em modo offline: resultados salvos neste dispositivo. O estoque será validado pelo servidor ao registrar a venda.</p>}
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
