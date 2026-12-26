import React, { useEffect, useState } from 'react'
import { api } from './api.js'
import { mensagemErro, moeda, quantidade } from './format.js'

const produtoVazio = () => ({ codigoBarras: '', descricao: '', precoVenda: '', estoqueAtual: '0' })
const decimalApi = value => String(value).trim().replace(',', '.')

export function PainelProdutos({ ocupado, sessaoEncerrada }) {
  const [produtos, setProdutos] = useState([])
  const [busca, setBusca] = useState('')
  const [termo, setTermo] = useState('')
  const [filtroStatus, setFiltroStatus] = useState('ATIVOS')
  const [estado, setEstado] = useState('carregando')
  const [formulario, setFormulario] = useState(produtoVazio)
  const [produtoEditado, setProdutoEditado] = useState(null)
  const [reposicao, setReposicao] = useState(null)
  const [confirmacaoStatus, setConfirmacaoStatus] = useState(null)
  const [quantidadeEntrada, setQuantidadeEntrada] = useState('')
  const [salvando, setSalvando] = useState(false)
  const [erro, setErro] = useState('')
  const [mensagem, setMensagem] = useState('')

  async function carregar(q = termo, status = filtroStatus) {
    setEstado('carregando')
    setErro('')
    try {
      setProdutos(await api.produtos(q, undefined, status))
      setEstado('pronto')
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else {
        setErro(mensagemErro(e, 'operacao'))
        setEstado('erro')
      }
    }
  }

  useEffect(() => { carregar('') }, [])

  function pesquisar(e) {
    e.preventDefault()
    const consulta = busca.trim()
    setTermo(consulta)
    setMensagem('')
    carregar(consulta)
  }

  function editar(produto) {
    setProdutoEditado(produto.id)
    setReposicao(null)
    setFormulario({
      codigoBarras: produto.codigoBarras || '',
      descricao: produto.descricao,
      precoVenda: String(produto.precoVenda).replace('.', ','),
      estoqueAtual: String(produto.estoqueAtual).replace('.', ',')
    })
    setMensagem('')
    setErro('')
  }

  function novoProduto() {
    setProdutoEditado(null)
    setReposicao(null)
    setFormulario(produtoVazio())
    setMensagem('')
    setErro('')
  }

  async function salvar(e) {
    e.preventDefault()
    if (salvando || ocupado) return
    setSalvando(true)
    setErro('')
    setMensagem('')
    const dados = {
      codigoBarras: formulario.codigoBarras.trim() || null,
      descricao: formulario.descricao.trim(),
      precoVenda: decimalApi(formulario.precoVenda),
      estoqueAtual: decimalApi(formulario.estoqueAtual)
    }
    try {
      const cadastrando = produtoEditado == null
      if (cadastrando) {
        await api.criarProduto(dados)
      } else {
        await api.atualizarProduto(produtoEditado, dados)
      }
      novoProduto()
      setMensagem(cadastrando ? 'Produto cadastrado.' : 'Produto atualizado.')
      await carregar(termo)
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else setErro(mensagemErro(e, 'operacao'))
    } finally {
      setSalvando(false)
    }
  }

  async function repor(e) {
    e.preventDefault()
    if (!reposicao || salvando || ocupado) return
    setSalvando(true)
    setErro('')
    setMensagem('')
    try {
      await api.reporEstoqueProduto(reposicao.id, decimalApi(quantidadeEntrada))
      setMensagem('Estoque reposto para ' + reposicao.descricao + '.')
      setReposicao(null)
      setQuantidadeEntrada('')
      await carregar(termo)
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else setErro(mensagemErro(e, 'operacao'))
    } finally {
      setSalvando(false)
    }
  }

  async function alterarStatus(produto) {
    if (salvando || ocupado) return
    const ativo = !produto.ativo
    setConfirmacaoStatus({ produto, ativo })
  }

  async function confirmarStatus() {
    if (!confirmacaoStatus || salvando || ocupado) return
    const { produto, ativo } = confirmacaoStatus
    setSalvando(true)
    setErro('')
    setMensagem('')
    try {
      await api.atualizarStatusProduto(produto.id, ativo)
      setConfirmacaoStatus(null)
      setMensagem(`Produto ${ativo ? 'reativado' : 'inativado'}: ${produto.descricao}.`)
      await carregar(termo)
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else setErro(mensagemErro(e, 'operacao'))
    } finally {
      setSalvando(false)
    }
  }

  return <section className="gestao-produtos" aria-label="Gestão de produtos">
    {confirmacaoStatus && <div className="modal-fundo" onMouseDown={e => { if (e.target === e.currentTarget && !salvando) setConfirmacaoStatus(null) }}>
      <section className="modal-confirmacao" role="dialog" aria-modal="true" aria-labelledby="titulo-confirmacao-status">
        <h2 id="titulo-confirmacao-status">{confirmacaoStatus.ativo ? 'Reativar produto' : 'Inativar produto'}</h2>
        <p>Deseja {confirmacaoStatus.ativo ? 'reativar' : 'inativar'} “{confirmacaoStatus.produto.descricao}”?</p>
        <div className="acoes-modal"><button type="button" className="secundario" disabled={salvando} onClick={() => setConfirmacaoStatus(null)}>Voltar</button>
          <button type="button" className="principal" disabled={salvando || ocupado} onClick={confirmarStatus}>{salvando ? 'Salvando…' : 'Confirmar'}</button></div>
      </section>
    </div>}
    <div className="gestao-topo">
      <div><h2>Gestão de produtos</h2><p>Cadastre, edite e reponha o estoque do catálogo ativo.</p></div>
      <button className="principal" onClick={novoProduto} disabled={ocupado || salvando}>Novo produto</button>
    </div>
    {erro && <p className="erro" role="alert">{erro}</p>}
    {mensagem && <p className="registro-caixa" role="status">{mensagem}</p>}

    <div className="gestao-produtos-grid">
      <section className="painel painel-lista-produtos">
        <div className="painel-titulo"><div><h3>Catálogo de produtos</h3><p>Até 50 ativos ou 100 inativos/todos por consulta.</p></div></div>
        <div className="filtros-status-produtos" role="group" aria-label="Filtrar produtos por status">
          {[['ATIVOS', 'Ativos'], ['INATIVOS', 'Inativos'], ['TODOS', 'Todos']].map(([status, rotulo]) =>
            <button key={status} type="button" className={filtroStatus === status ? 'principal' : 'secundario'}
              aria-pressed={filtroStatus === status} disabled={ocupado || salvando || estado === 'carregando'}
              onClick={() => { setFiltroStatus(status); setMensagem(''); carregar(termo, status) }}>{rotulo}</button>)}
        </div>
        <form className="busca busca-admin-produtos" onSubmit={pesquisar}>
          <label className="sr-only" htmlFor="busca-admin-produtos">Descrição ou código de barras</label>
          <input id="busca-admin-produtos" value={busca} onChange={e => setBusca(e.target.value)} placeholder="Descrição ou código de barras" maxLength={150}/>
          <button className="principal" disabled={ocupado || salvando}>Pesquisar</button>
          <button type="button" className="secundario" disabled={ocupado || salvando} onClick={() => { setBusca(''); setTermo(''); setMensagem(''); carregar('') }}>Limpar</button>
        </form>
        <div className="catalogo-controles"><span className="resumo" role="status">{estado === 'carregando' ? 'Carregando produtos…' : estado === 'pronto' ? produtos.length + ' produto(s)' : 'Consulta indisponível'}</span></div>
        {estado === 'carregando' ? <div className="vazio"><p role="status">Carregando o catálogo…</p></div>
          : estado === 'erro' ? <div className="vazio"><h3>Consulta indisponível</h3><button className="secundario" onClick={() => carregar(termo)}>Tentar novamente</button></div>
            : produtos.length === 0 ? <div className="vazio"><h3>Nenhum produto encontrado</h3><p>Tente outra descrição ou código.</p></div>
              : <div className="tabela-scroll"><table className="tabela-produtos tabela-admin-produtos"><thead><tr><th>Produto</th><th>Estoque</th><th className="numero">Preço</th><th>Ações</th></tr></thead><tbody>
                {produtos.map(produto => <tr key={produto.id}>
                  <td><strong className="produto">{produto.descricao}</strong><small className="codigo">{produto.codigoBarras || 'Sem código'}</small></td>
                  <td>{quantidade(produto.estoqueAtual)}</td>
                  <td className="numero preco">{moeda(produto.precoVenda)}</td>
                  <td><div className="acoes-produto"><button className="secundario" disabled={ocupado || salvando} onClick={() => editar(produto)}>Editar</button><button className="secundario" disabled={ocupado || salvando} onClick={() => { setReposicao(produto); setProdutoEditado(null); setQuantidadeEntrada(''); setErro(''); setMensagem('') }}>Repor</button><button className="secundario" disabled={ocupado || salvando} onClick={() => alterarStatus(produto)}>{produto.ativo ? 'Inativar' : 'Reativar'}</button></div></td>
                </tr>)}
              </tbody></table></div>}
      </section>

      <section className="painel painel-form-produto">
        {reposicao ? <>
          <div className="painel-titulo"><div><h3>Reposição de estoque</h3><p>{reposicao.descricao} · saldo atual {quantidade(reposicao.estoqueAtual)}</p></div></div>
          <form className="form-caixa" onSubmit={repor}>
            <label htmlFor="quantidade-reposicao">Quantidade a adicionar</label>
            <input id="quantidade-reposicao" value={quantidadeEntrada} onChange={e => setQuantidadeEntrada(e.target.value)} inputMode="decimal" placeholder="Ex.: 12,000" min="0.001" step="0.001" required disabled={ocupado || salvando}/>
            <p>Use até três casas decimais. A quantidade será somada ao saldo atual.</p>
            <div className="acoes-form-produto"><button type="button" className="secundario" onClick={() => setReposicao(null)} disabled={salvando}>Cancelar</button><button className="principal" disabled={ocupado || salvando}>{salvando ? 'Salvando…' : 'Confirmar reposição'}</button></div>
          </form>
        </> : <>
          <div className="painel-titulo"><div><h3>{produtoEditado == null ? 'Cadastrar produto' : 'Editar produto'}</h3><p>Descrição, preço e estoque inicial são obrigatórios.</p></div></div>
          <form className="form-caixa" onSubmit={salvar}>
            <label htmlFor="produto-codigo">Código de barras</label>
            <input id="produto-codigo" value={formulario.codigoBarras} onChange={e => setFormulario({ ...formulario, codigoBarras: e.target.value })} maxLength={50} placeholder="Opcional" disabled={ocupado || salvando}/>
            <label htmlFor="produto-descricao">Descrição</label>
            <input id="produto-descricao" value={formulario.descricao} onChange={e => setFormulario({ ...formulario, descricao: e.target.value })} maxLength={150} required disabled={ocupado || salvando}/>
            <div className="campos-produto-duplos">
              <div><label htmlFor="produto-preco">Preço de venda (R$)</label><input id="produto-preco" value={formulario.precoVenda} onChange={e => setFormulario({ ...formulario, precoVenda: e.target.value })} inputMode="decimal" placeholder="0,00" min="0.01" step="0.01" required disabled={ocupado || salvando}/></div>
              <div><label htmlFor="produto-estoque">Estoque {produtoEditado == null ? 'inicial' : 'atual'}</label><input id="produto-estoque" value={formulario.estoqueAtual} onChange={e => setFormulario({ ...formulario, estoqueAtual: e.target.value })} inputMode="decimal" placeholder="0,000" min="0" step="0.001" required disabled={ocupado || salvando}/></div>
            </div>
            <p>Produtos novos entram como unidade. O tipo pesável continua sendo administrado pelo desktop.</p>
            <div className="acoes-form-produto"><button type="button" className="secundario" onClick={novoProduto} disabled={ocupado || salvando}>Limpar formulário</button><button className="principal" disabled={ocupado || salvando}>{salvando ? 'Salvando…' : produtoEditado == null ? 'Cadastrar produto' : 'Salvar alterações'}</button></div>
          </form>
        </>}
      </section>
    </div>
  </section>
}
