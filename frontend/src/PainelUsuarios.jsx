import React, { useEffect, useState } from 'react'
import { api } from './api.js'
import { mensagemErro } from './format.js'

export function PainelUsuarios({ sessaoEncerrada }) {
  const [lista, setLista] = useState([])
  const [modal, setModal] = useState('')
  const [alvo, setAlvo] = useState(null)
  const [perfilAprovado, setPerfilAprovado] = useState('OPERADOR')
  const [filtro, setFiltro] = useState('todos')
  const [erro, setErro] = useState('')
  const [ok, setOk] = useState('')
  const [busy, setBusy] = useState(false)
  const [mostrarSenha, setMostrarSenha] = useState(false)
  const [mostrarConfirmacao, setMostrarConfirmacao] = useState(false)
  async function carregar() { try { setLista(await api.usuarios()); setErro('') } catch (e) { if (e.status === 401) sessaoEncerrada(); else setErro(mensagemErro(e, 'operacao')) } }
  useEffect(() => { carregar() }, [])
  const pendentes = lista.filter(item => item.solicitacaoPendente)
  const visiveis = filtro === 'pendentes' ? pendentes : lista
  async function salvar(event) {
    event.preventDefault(); setBusy(true); setErro(''); setOk('')
    const form = new FormData(event.currentTarget)
    try {
      if (modal === 'criar') {
        const senha = String(form.get('senha'))
        if (senha !== String(form.get('confirmarSenha'))) { setErro('As senhas não conferem. Digite a mesma senha nos dois campos.'); return }
        await api.criarUsuario({ nome: String(form.get('nome')).trim(), login: String(form.get('login')).trim(), perfil: String(form.get('perfil')), cargoFuncao: String(form.get('cargoFuncao')).trim(), contato: String(form.get('contato')).trim(), ativo: form.get('ativo') === 'true', senha })
        setOk('Usuário criado.')
      } else if (modal === 'status') { await api.atualizarStatusUsuario(alvo.id, alvo.status !== 'ATIVO'); setOk('Status atualizado.') }
      else if (modal === 'senha') { await api.redefinirSenhaUsuario(alvo.id, String(form.get('senha'))); setOk('Senha temporária atualizada. Entregue ao usuário por um canal seguro.') }
      else if (modal === 'aprovar') { await api.aprovarSolicitacaoUsuario(alvo.id, perfilAprovado); setOk('Solicitação aprovada e conta ativada.') }
      else if (modal === 'recusar') { await api.recusarSolicitacaoUsuario(alvo.id); setOk('Solicitação recusada e removida.') }
      setModal(''); await carregar()
    } catch (e) { if (e.status === 401) sessaoEncerrada(); else setErro(mensagemErro(e, 'operacao')) }
    finally { setBusy(false) }
  }
  const campoSenha = (nome, titulo, confirmacao = false) => <label>{titulo}<span className="campo-senha"><input name={nome} type={(confirmacao ? mostrarConfirmacao : mostrarSenha) ? 'text' : 'password'} required minLength={12} maxLength={72} autoComplete="new-password"/><button type="button" className="mostrar-senha" aria-label={(confirmacao ? mostrarConfirmacao : mostrarSenha) ? 'Ocultar senha' : 'Mostrar senha'} onClick={() => confirmacao ? setMostrarConfirmacao(v => !v) : setMostrarSenha(v => !v)}>{(confirmacao ? mostrarConfirmacao : mostrarSenha) ? '◉' : '◎'}</button></span></label>
  return <section className="painel painel-usuarios"><header className="painel-titulo"><div><h2>Usuários</h2><p>Gerencie acessos e contas aguardando ativação.</p></div><button className="principal" onClick={() => { setModal('criar'); setErro(''); setMostrarSenha(false); setMostrarConfirmacao(false) }}>Novo usuário</button></header>
    <div className="filtros-usuarios"><button className={filtro === 'pendentes' ? 'principal' : 'secundario'} onClick={() => setFiltro(filtro === 'pendentes' ? 'todos' : 'pendentes')}>Solicitações pendentes <span className="contador-pendentes">{pendentes.length}</span></button><span>{filtro === 'pendentes' ? 'Exibindo solicitações aguardando aprovação' : 'Todos os usuários'}</span></div>
    {erro && <p className="erro" role="alert">{erro}</p>}{ok && <p className="sucesso" role="status">{ok}</p>}
    <div className="tabela-responsiva"><table className="tabela-usuarios"><thead><tr><th>Nome</th><th>Login</th><th>Perfil</th><th>Cargo/Função</th><th>Contato</th><th>Status</th><th>Ações</th></tr></thead><tbody>{visiveis.map(item => <tr key={item.id}><td data-label="Nome">{item.nome}{item.observacaoSolicitacao && <small className="observacao-usuario">{item.observacaoSolicitacao}</small>}</td><td data-label="Login">{item.login}</td><td data-label="Perfil">{item.perfil}</td><td data-label="Cargo/Função">{item.cargoFuncao || '—'}</td><td data-label="Contato">{item.contato || '—'}</td><td data-label="Status"><span className={'etiqueta-status ' + item.status.toLowerCase()}>{item.solicitacaoPendente ? 'PENDENTE' : item.status}</span></td><td data-label="Ações"><div className="acoes-usuario">{item.solicitacaoPendente ? <><button className="principal" onClick={() => { setAlvo(item); setPerfilAprovado('OPERADOR'); setModal('aprovar') }}>Aprovar</button><button className="secundario" onClick={() => { setAlvo(item); setModal('recusar') }}>Recusar</button></> : <><button className="secundario" onClick={() => { setAlvo(item); setModal('status') }}>{item.status === 'ATIVO' ? 'Inativar' : 'Ativar'}</button><button className="secundario" onClick={() => { setAlvo(item); setModal('senha') }}>Redefinir senha</button></>}</div></td></tr>)}</tbody></table>{!visiveis.length && <p className="vazio-usuarios">{filtro === 'pendentes' ? 'Nenhuma solicitação pendente.' : 'Nenhum usuário cadastrado.'}</p>}</div>
    {modal && <div className="modal-fundo"><section className="modal-cartao" role="dialog" aria-modal="true" aria-labelledby="titulo-modal-usuario"><button className="fechar-modal" onClick={() => setModal('')} aria-label="Fechar">×</button><h2 id="titulo-modal-usuario">{modal === 'criar' ? 'Novo usuário' : modal === 'status' ? (alvo.status === 'ATIVO' ? 'Inativar usuário' : 'Ativar usuário') : modal === 'senha' ? 'Redefinir senha' : modal === 'aprovar' ? 'Aprovar solicitação' : 'Recusar solicitação'}</h2>
      {modal === 'aprovar' ? <form className="form-usuario" onSubmit={salvar}><p>Escolha o perfil final de {alvo.nome}.</p><label>Perfil<select value={perfilAprovado} onChange={e => setPerfilAprovado(e.target.value)}><option value="OPERADOR">OPERADOR</option><option value="ADMIN">ADMIN</option></select></label><div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>{busy ? 'Aprovando…' : 'Aprovar e ativar'}</button></div></form>
        : modal === 'recusar' ? <form onSubmit={salvar}><p>Remover a solicitação de {alvo.nome}? Só é possível remover contas sem vendas ou movimentações vinculadas.</p><div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>{busy ? 'Removendo…' : 'Recusar'}</button></div></form>
          : modal === 'status' ? <><p>{alvo.status === 'ATIVO' ? `Inativar ${alvo.nome}?` : `Ativar ${alvo.nome}?`}</p><form onSubmit={salvar}><div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>Confirmar</button></div></form></>
            : <form className="form-usuario" onSubmit={salvar}>{modal === 'criar' ? <><label>Nome completo<input name="nome" required maxLength={120}/></label><label>Login<input name="login" required minLength={3} maxLength={50} pattern="[A-Za-z0-9._-]+" title="Sem espaços; use letras, números, ponto, hífen ou sublinhado."/></label><label>Perfil<select name="perfil"><option value="OPERADOR">OPERADOR</option><option value="ADMIN">ADMIN</option></select></label><label>Cargo/Função<input name="cargoFuncao" maxLength={120}/></label><label>Contato<input name="contato" maxLength={160}/></label><label>Status inicial<select name="ativo"><option value="true">Ativo</option><option value="false">Inativo</option></select></label>{campoSenha('senha', 'Senha')}{campoSenha('confirmarSenha', 'Confirmar senha', true)}</> : <><p>Informe uma senha temporária forte e entregue ao usuário por um canal seguro.</p>{campoSenha('senha', 'Senha temporária')}</>}<div className="acoes-modal"><button type="button" className="secundario" onClick={() => setModal('')}>Cancelar</button><button className="principal" disabled={busy}>{busy ? 'Salvando…' : modal === 'criar' ? 'Criar usuário' : 'Redefinir senha'}</button></div></form>}</section></div>}
  </section>
}
