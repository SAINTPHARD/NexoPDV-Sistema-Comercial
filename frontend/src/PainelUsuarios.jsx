import React, { useEffect, useState } from 'react'
import { api } from './api.js'
import { mensagemErro } from './format.js'

export function PainelUsuarios({ usuario, sessaoEncerrada }) {
  const [lista, setLista] = useState([])
  const [modal, setModal] = useState('')
  const [alvo, setAlvo] = useState(null)
  const [erro, setErro] = useState('')
  const [ok, setOk] = useState('')
  const [busy, setBusy] = useState(false)
  async function carregar() { try { setLista(await api.usuarios()); setErro('') } catch (e) { if (e.status === 401) sessaoEncerrada(); else setErro(mensagemErro(e, 'operacao')) } }
  useEffect(() => { carregar() }, [])
  async function salvar(event) {
    event.preventDefault(); setBusy(true); setErro(''); setOk('')
    const form = new FormData(event.currentTarget)
    try {
      if (modal === 'criar') { await api.criarUsuario({ nome: String(form.get('nome')).trim(), login: String(form.get('login')).trim(), perfil: String(form.get('perfil')), senha: String(form.get('senha')) }); setOk('Usuário criado.') }
      if (modal === 'status') { await api.atualizarStatusUsuario(alvo.id, alvo.status !== 'ATIVO'); setOk('Status atualizado.') }
      if (modal === 'senha') { await api.redefinirSenhaUsuario(alvo.id, String(form.get('senha'))); setOk('Senha temporária atualizada. Entregue ao usuário por um canal seguro.') }
      setModal(''); await carregar()
    } catch (e) { if (e.status === 401) sessaoEncerrada(); else setErro(mensagemErro(e, 'operacao')) }
    finally { setBusy(false) }
  }
  return <section className="painel painel-usuarios"><header className="painel-titulo"><div><h2>Usuários</h2><p>Gerencie acessos e contas aguardando ativação.</p></div><button className="principal" onClick={() => { setModal('criar'); setErro('') }}>Criar usuário</button></header>{erro && <p className="erro" role="alert">{erro}</p>}{ok && <p className="sucesso" role="status">{ok}</p>}<div className="tabela-responsiva"><table className="tabela-usuarios"><thead><tr><th>Login</th><th>Nome</th><th>Perfil</th><th>Status</th><th>Ações</th></tr></thead><tbody>{lista.map(item => <tr key={item.id}><td data-label="Login">{item.login}</td><td data-label="Nome">{item.nome}</td><td data-label="Perfil">{item.perfil}</td><td data-label="Status"><span className={'etiqueta-status ' + item.status.toLowerCase()}>{item.status}</span></td><td data-label="Ações"><div className="acoes-usuario"><button className="secundario" onClick={() => { setAlvo(item); setModal('status') }}>{item.status === 'ATIVO' ? 'Inativar' : 'Ativar'}</button><button className="secundario" onClick={() => { setAlvo(item); setModal('senha') }}>Redefinir senha</button></div></td></tr>)}</tbody></table>{!lista.length && <p className="vazio-usuarios">Nenhum usuário cadastrado.</p>}</div>{modal && <div className="modal-fundo"><section className="modal-cartao" role="dialog" aria-modal="true" aria-labelledby="titulo-modal-usuario"><button className="fechar-modal" onClick={() => setModal('')} aria-label="Fechar">×</button><h2 id="titulo-modal-usuario">{modal === 'criar' ? 'Criar usuário' : modal === 'status' ? (alvo.status === 'ATIVO' ? 'Inativar usuário' : 'Ativar usuário') : 'Redefinir senha'}</h2>{modal === 'status' ? <><p>{alvo.status === 'ATIVO' ? `Inativar ${alvo.nome}?` : `Ativar ${alvo.nome}?`}</p><form onSubmit={salvar}><div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>{busy ? 'Salvando…' : 'Confirmar'}</button></div></form></> : <form className="form-usuario" onSubmit={salvar}>{modal === 'criar' ? <><label>Nome<input name="nome" required maxLength={120}/></label><label>Login<input name="login" required minLength={3} maxLength={50}/></label><label>Perfil<select name="perfil"><option value="OPERADOR">Operador</option><option value="ADMIN">Administrador</option></select></label><label>Senha (12 a 72 bytes)<input name="senha" type="password" required minLength={12} maxLength={72} autoComplete="new-password"/></label></> : <><p>Informe uma senha temporária forte e entregue ao usuário por um canal seguro.</p><label>Senha temporária<input name="senha" type="password" required minLength={12} maxLength={72} autoComplete="new-password"/></label></>}<div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>{busy ? 'Salvando…' : modal === 'criar' ? 'Criar usuário' : 'Redefinir senha'}</button></div></form>}</section></div>}</section>
}
