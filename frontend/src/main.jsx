import React, { useEffect, useRef, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { api } from './api.js'
import { moeda, quantidade, mensagemErro } from './format.js'
import './style.css'

function Marca() {
  return <div className="marca"><span className="marca-icone" aria-hidden="true">N</span><div><strong>Nexo PDV</strong><small>Terminal web</small></div></div>
}

function App() {
  const [estado, setEstado] = useState('carregando')
  const [usuario, setUsuario] = useState(null)
  const [erro, setErro] = useState('')
  const [ocupado, setOcupado] = useState(false)
  async function restaurar() {
    setEstado('carregando'); setErro('')
    try {
      setUsuario(await api.me()); setEstado('autenticado')
    } catch (e) {
      setUsuario(null)
      setEstado(e.status === 401 ? 'login' : 'indisponivel')
    }
  }
  useEffect(() => { restaurar() }, [])
  function sessaoEncerrada() {
    setUsuario(null); setEstado('login'); setErro('Sessão encerrada. Entre novamente.')
  }
  async function entrar(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setOcupado(true); setErro('')
    try {
      await api.login(String(form.get('login')).trim(), String(form.get('senha')))
      setUsuario(await api.me()); setEstado('autenticado')
    } catch (e) {
      setErro(mensagemErro(e, 'login'))
    } finally {
      setOcupado(false)
    }
  }
  async function sair() {
    setOcupado(true); setErro('')
    try {
      await api.logout(); setUsuario(null); setEstado('login')
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else setErro(mensagemErro(e, 'logout'))
    } finally { setOcupado(false) }
  }
  if (estado === 'carregando') return <main className="centro"><Marca/><p role="status">Verificando a sessão…</p></main>
  if (estado === 'indisponivel') return <main className="centro"><Marca/><section className="login-card"><h1>Servidor indisponível</h1><p>Confira se a API Nexo e o PostgreSQL estão em execução neste computador.</p><button className="principal" onClick={restaurar}>Tentar novamente</button></section></main>
  if (estado === 'login') return <main className="entrada"><section className="entrada-lateral"><Marca/><div><p className="sobrelinha">NEXO COMERCIAL</p><h1>Seu comércio,<br/>conectado à operação.</h1><p>Acesse o catálogo do Nexo diretamente pelo navegador, usando os dados do sistema local.</p></div><small>Rede local · Primeira etapa web</small></section><section className="entrada-form"><div className="login-card"><h1>Entrar no Nexo</h1><p>Use uma conta ativa do seu PDV.</p><form onSubmit={entrar}><label htmlFor="login">Usuário</label><input id="login" name="login" autoComplete="username" maxLength={50} required autoFocus/><label htmlFor="senha">Senha</label><input id="senha" name="senha" type="password" autoComplete="current-password" required/><div role="alert" className={erro ? 'erro' : ''}>{erro}</div><button className="principal" disabled={ocupado}>{ocupado ? 'Entrando…' : 'Entrar'}</button></form></div></section></main>
  return <Catalogo usuario={usuario} sair={sair} ocupado={ocupado} erroSessao={erro} sessaoEncerrada={sessaoEncerrada}/>
}

function Catalogo({ usuario, sair, ocupado, erroSessao, sessaoEncerrada }) {
  const [busca, setBusca] = useState('')
  const [termo, setTermo] = useState('')
  const [versao, setVersao] = useState(0)
  const [produtos, setProdutos] = useState([])
  const [estado, setEstado] = useState('carregando')
  const input = useRef(null)
  useEffect(() => {
    const controller = new AbortController()
    setEstado('carregando'); setProdutos([])
    api.produtos(termo, controller.signal)
      .then(dados => { if (!controller.signal.aborted) { setProdutos(dados); setEstado('pronto') } })
      .catch(e => {
        if (controller.signal.aborted) return
        if (e.status === 401) sessaoEncerrada()
        else setEstado('erro')
      })
    return () => controller.abort()
  }, [termo, versao])
  function pesquisar(e) {
    e.preventDefault()
    setTermo(busca.trim())
    setVersao(v => v + 1)
  }
  function limpar() {
    setBusca(''); setTermo(''); setVersao(v => v + 1); input.current?.focus()
  }
  return <div className="app">
    <aside className="sidebar"><Marca/><div className="sidebar-grupo"><span className="sobrelinha">Operação</span><div className="nav-atual" aria-current="page"><span aria-hidden="true">▦</span> Catálogo de produtos</div></div><div className="sidebar-rodape"><span className="ponto"></span><span>Servidor local</span><small>Consulta · 0.1.0</small></div></aside>
    <main className="conteudo">
      <header className="topo"><div><p className="sobrelinha">Nexo / Operação</p><h1>Catálogo de produtos</h1></div><div className="usuario"><span className="avatar" aria-hidden="true">{usuario.nome?.trim().charAt(0).toUpperCase() || 'N'}</span><div><strong>{usuario.nome}</strong><small>{usuario.perfil === 'ADMIN' ? 'Administrador' : 'Operador'}</small></div><button className="secundario" onClick={sair} disabled={ocupado}>Sair</button></div></header>
      {erroSessao && <p role="alert" className="erro">{erroSessao}</p>}
      <section className="painel">
        <div className="painel-titulo"><div><h2>Produtos ativos</h2><p>Busque pelo nome ou código de barras.</p></div><span className="chip">Somente consulta</span></div>
        <form className="busca" onSubmit={pesquisar}><label className="sr-only" htmlFor="busca">Nome ou código de barras</label><input id="busca" ref={input} value={busca} onChange={e => setBusca(e.target.value)} placeholder="Digite a descrição ou escaneie o código" maxLength={150} autoFocus/><button className="principal">Pesquisar</button><button type="button" className="secundario" onClick={limpar}>Limpar</button></form>
        <div className="resumo" role="status">{estado === 'carregando' ? 'Buscando produtos…' : estado === 'erro' ? 'Não foi possível consultar os produtos.' : produtos.length + ' resultado(s)' + (termo ? ' para “' + termo + '”' : '')}</div>
        {estado === 'erro' ? <div className="vazio"><h3>Conexão com a API indisponível</h3><p>Verifique se o servidor local continua em execução.</p><button className="secundario" onClick={() => setVersao(v => v + 1)}>Tentar novamente</button></div> :
          estado === 'pronto' && produtos.length === 0 ? <div className="vazio"><h3>Nenhum produto encontrado</h3><p>Tente outro código ou descrição.</p></div> :
          estado === 'pronto' && <div className="tabela-scroll"><table><thead><tr><th>Produto</th><th>Código de barras</th><th>Estoque</th><th>Unidade</th><th className="numero">Preço de venda</th></tr></thead><tbody>{produtos.map(p => <tr key={p.id}><td className="produto">{p.descricao}</td><td className="codigo">{p.codigoBarras || '—'}</td><td><span className={Number(p.estoqueAtual) <= 0 ? 'sem-estoque' : ''}>{quantidade(p.estoqueAtual)}</span></td><td>{p.pesavel ? 'Peso' : 'Unidade'}</td><td className="numero preco">{moeda(p.precoVenda)}</td></tr>)}</tbody></table></div>}
        <footer className="painel-rodape">Até 50 produtos por consulta. Informe um termo mais específico para refinar.</footer>
      </section>
      <section className="nota"><strong>Frente de caixa web em desenvolvimento</strong><p>Esta etapa consulta os dados reais do Nexo. A abertura de caixa, venda, pagamento e baixa de estoque ainda são realizadas no aplicativo desktop.</p></section>
    </main>
  </div>
}

createRoot(document.getElementById('root')).render(<App/>)
