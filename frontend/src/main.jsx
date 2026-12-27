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
  const [mostrarSenha, setMostrarSenha] = useState(false)
  const [modal, setModal] = useState('')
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
      await api.login(String(form.get('login')).trim(), String(form.get('senha')), form.get('lembrar') === 'on')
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
  if (estado === 'indisponivel') return <main className="centro"><Marca/><section className="login-card"><h1>Servidor indisponível</h1><p>Não foi possível conectar à API Nexo. O servidor pode estar iniciando. Aguarde alguns instantes e tente novamente.</p><button className="principal" onClick={restaurar}>Tentar novamente</button></section></main>
  if (estado === 'login') return <main className="entrada"><section className="entrada-lateral"><Marca/><div><p className="sobrelinha">NEXO COMERCIAL</p><h1>Seu comércio,<br/>conectado à operação.</h1><p>Abra o caixa e prepare vendas diretamente pelo navegador, usando os dados do sistema local.</p></div><small>{servidorAmbiente}</small></section><section className="entrada-form"><div className="login-card"><h1>Entrar no Nexo</h1><p>Use uma conta ativa do seu PDV.</p><form onSubmit={entrar}><label htmlFor="login">Usuário</label><input id="login" name="login" autoComplete="username" maxLength={50} required autoFocus/><label htmlFor="senha">Senha</label><div className="campo-senha"><input id="senha" name="senha" type={mostrarSenha ? 'text' : 'password'} autoComplete="current-password" required/><button type="button" className="mostrar-senha" aria-label={mostrarSenha ? 'Ocultar senha' : 'Mostrar senha'} aria-pressed={mostrarSenha} onClick={() => setMostrarSenha(v => !v)}>{mostrarSenha ? '◉' : '◎'}</button></div><label className="lembrar"><input type="checkbox" name="lembrar"/> Permanecer conectado por 7 dias</label><div role="alert" className={erro ? 'erro' : ''}>{erro}</div><button className="principal" disabled={ocupado}>{ocupado ? 'Entrando…' : 'Entrar'}</button></form><div className="login-links"><button type="button" className="link" onClick={() => setModal('senha')}>Esqueci minha senha</button><button type="button" className="secundario" onClick={() => setModal('conta')}>Solicitar / Criar conta</button></div></div></section>{modal && <ModalLogin tipo={modal} fechar={() => setModal('')} mostrarErro={setErro}/>}</main>
  return <Terminal usuario={usuario} sair={sair} ocupado={ocupado} erroSessao={erro} sessaoEncerrada={sessaoEncerrada}/>
}

function ModalLogin({ tipo, fechar, mostrarErro }) {
  const [resultado, setResultado] = useState('')
  const [erro, setErro] = useState('')
  const [busy, setBusy] = useState(false)
  const [mostrarSenha, setMostrarSenha] = useState(false)
  const [mostrarConfirmacao, setMostrarConfirmacao] = useState(false)
  async function enviar(event) {
    event.preventDefault(); setBusy(true); setResultado('')
    const dados = new FormData(event.currentTarget)
    if (String(dados.get('senha')) !== String(dados.get('confirmarSenha'))) {
      setErro('As senhas não conferem. Digite a mesma senha nos dois campos.'); setBusy(false); return
    }
    setErro('')
    try {
      const resposta = await api.solicitarConta({ nome: String(dados.get('nome')).trim(), login: String(dados.get('login')).trim(), senha: String(dados.get('senha')), cargoFuncao: String(dados.get('cargoFuncao')), contato: String(dados.get('contato')).trim(), observacaoSolicitacao: String(dados.get('observacaoSolicitacao')).trim() })
      setResultado(resposta.primeiroAdmin ? resposta.mensagem : 'Sua solicitação foi encaminhada para aprovação do gerente.')
    } catch (e) { setErro(mensagemErro(e, 'login')) }
    finally { setBusy(false) }
  }
  return <div className="modal-fundo" role="presentation" onMouseDown={e => { if (e.target === e.currentTarget) fechar() }}><section className="modal-cartao" role="dialog" aria-modal="true" aria-labelledby="titulo-modal-login"><button className="fechar-modal" type="button" aria-label="Fechar" onClick={fechar}>×</button>{tipo === 'senha' ? <><h2 id="titulo-modal-login">Recuperar acesso</h2><p>Peça a redefinição de senha ao gerente ou administrador do PDV. Por segurança, este sistema não envia links por e-mail; um ADMIN pode definir uma senha temporária na área Usuários.</p><button className="principal" onClick={fechar}>Entendi</button></> : <><h2 id="titulo-modal-login">Solicitar ou criar conta</h2><p>Se ainda não existe administrador, a primeira conta vira ADMIN. As próximas solicitações aguardam aprovação do gerente.</p>{resultado ? <div role="status" className="sucesso">{resultado}</div> : <form className="form-usuario" onSubmit={enviar}><label>Nome completo<input name="nome" required maxLength={120}/></label><label>Login<input name="login" required minLength={3} maxLength={50} pattern="[A-Za-z0-9._-]+" title="Use letras, números, ponto, hífen ou sublinhado, sem espaços." autoComplete="username"/></label><label>Função/Cargo desejado<select name="cargoFuncao" required><option value="">Selecione</option><option>Operador de caixa</option><option>Estoquista</option><option>Supervisor</option><option>Gerente</option></select></label><label>E-mail ou telefone (opcional)<input name="contato" maxLength={160}/></label><label>Observação/Turno (opcional)<textarea name="observacaoSolicitacao" maxLength={500} rows={3}/></label><label>Senha (mínimo 12 caracteres)<span className="campo-senha"><input name="senha" type={mostrarSenha ? 'text' : 'password'} required minLength={12} maxLength={72} autoComplete="new-password"/><button type="button" className="mostrar-senha" aria-label={mostrarSenha ? 'Ocultar senha' : 'Mostrar senha'} onClick={() => setMostrarSenha(v => !v)}>{mostrarSenha ? '◉' : '◎'}</button></span></label><label>Confirmar senha<span className="campo-senha"><input name="confirmarSenha" type={mostrarConfirmacao ? 'text' : 'password'} required minLength={12} maxLength={72} autoComplete="new-password"/><button type="button" className="mostrar-senha" aria-label={mostrarConfirmacao ? 'Ocultar confirmação' : 'Mostrar confirmação'} onClick={() => setMostrarConfirmacao(v => !v)}>{mostrarConfirmacao ? '◉' : '◎'}</button></span></label>{erro && <p className="erro" role="alert">{erro}</p>}<button className="principal" disabled={busy}>{busy ? 'Enviando…' : 'Enviar solicitação'}</button></form>}</>}</section></div>
}

createRoot(document.getElementById('root')).render(<App/>)
