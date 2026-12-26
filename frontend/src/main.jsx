import React, { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { api } from './api.js'
import { mensagemErro, servidorAmbiente } from './format.js'
import { Terminal, Marca } from './Terminal.jsx'
import './style.css'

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
    setUsuario(null); setEstado('login'); setErro('SessÃ£o encerrada. Entre novamente.')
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
  if (estado === 'carregando') return <main className="centro"><Marca/><p role="status">Verificando a sessÃ£oâ€¦</p></main>
  if (estado === 'indisponivel') return <main className="centro"><Marca/><section className="login-card"><h1>Servidor indisponÃ­vel</h1><p>Confira se a API Nexo e o PostgreSQL estÃ£o em execuÃ§Ã£o neste computador.</p><button className="principal" onClick={restaurar}>Tentar novamente</button></section></main>
  if (estado === 'login') return <main className="entrada"><section className="entrada-lateral"><Marca/><div><p className="sobrelinha">NEXO COMERCIAL</p><h1>Seu comÃ©rcio,<br/>conectado Ã  operaÃ§Ã£o.</h1><p>Abra o caixa e prepare vendas diretamente pelo navegador, usando os dados do sistema local.</p></div><small>{servidorAmbiente}</small></section><section className="entrada-form"><div className="login-card"><h1>Entrar no Nexo</h1><p>Use uma conta ativa do seu PDV.</p><form onSubmit={entrar}><label htmlFor="login">UsuÃ¡rio</label><input id="login" name="login" autoComplete="username" maxLength={50} required autoFocus/><label htmlFor="senha">Senha</label><input id="senha" name="senha" type="password" autoComplete="current-password" required/><div role="alert" className={erro ? 'erro' : ''}>{erro}</div><button className="principal" disabled={ocupado}>{ocupado ? 'Entrandoâ€¦' : 'Entrar'}</button></form></div></section></main>
  return <Terminal usuario={usuario} sair={sair} ocupado={ocupado} erroSessao={erro} sessaoEncerrada={sessaoEncerrada}/>
}

createRoot(document.getElementById('root')).render(<App/>)
