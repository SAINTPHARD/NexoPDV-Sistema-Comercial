import React, { useEffect, useState } from 'react'
import { api } from './api.js'
import { mensagemErro, moeda, quantidade } from './format.js'

const dataHora = valor => valor
  ? new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(valor))
  : '—'

export function PainelHistoricoVendas({ sessaoEncerrada }) {
  const [filtros, setFiltros] = useState({ vendaId: '', inicio: '', fim: '' })
  const [vendas, setVendas] = useState([])
  const [selecionada, setSelecionada] = useState(null)
  const [estado, setEstado] = useState('carregando')
  const [erro, setErro] = useState('')

  async function carregar(consulta = filtros) {
    setEstado('carregando')
    setErro('')
    try {
      const resultado = await api.historicoVendas(consulta)
      setVendas(resultado)
      setSelecionada(resultado[0]?.id ?? null)
      setEstado('pronto')
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else {
        setErro(mensagemErro(e, 'operacao'))
        setEstado('erro')
      }
    }
  }

  useEffect(() => { carregar({}) }, [])

  function pesquisar(evento) {
    evento.preventDefault()
    carregar(filtros)
  }

  function limpar() {
    const vazio = { vendaId: '', inicio: '', fim: '' }
    setFiltros(vazio)
    carregar(vazio)
  }

  const vendaSelecionada = vendas.find(venda => venda.id === selecionada)

  return <section className="historico-vendas" aria-label="Histórico de vendas">
    <div className="gestao-topo">
      <div><h2>Histórico de vendas</h2><p>Consulta de vendas registradas e itens persistidos.</p></div>
    </div>
    {erro && <p className="erro" role="alert">{erro}</p>}
    <section className="painel">
      <form className="filtros-historico" onSubmit={pesquisar}>
        <div><label htmlFor="historico-venda-id">Venda Nº</label><input id="historico-venda-id" type="number" min="1" step="1" value={filtros.vendaId} onChange={e => setFiltros({ ...filtros, vendaId: e.target.value })} placeholder="Qualquer venda"/></div>
        <div><label htmlFor="historico-inicio">De</label><input id="historico-inicio" type="date" value={filtros.inicio} onChange={e => setFiltros({ ...filtros, inicio: e.target.value })}/></div>
        <div><label htmlFor="historico-fim">Até</label><input id="historico-fim" type="date" value={filtros.fim} onChange={e => setFiltros({ ...filtros, fim: e.target.value })}/></div>
        <div className="acoes-filtro-historico"><button className="principal" disabled={estado === 'carregando'}>Pesquisar</button><button type="button" className="secundario" onClick={limpar} disabled={estado === 'carregando'}>Limpar</button></div>
      </form>
      <p className="resumo" role="status">{estado === 'carregando' ? 'Consultando vendas…' : estado === 'erro' ? 'Consulta indisponível' : `${vendas.length} venda(s) · máximo de 50 por consulta`}</p>
    </section>

    {estado === 'carregando' ? <section className="painel vazio"><p role="status">Carregando histórico…</p></section>
      : estado === 'erro' ? <section className="painel vazio"><button className="secundario" onClick={() => carregar()}>Tentar novamente</button></section>
        : vendas.length === 0 ? <section className="painel vazio"><h3>Nenhuma venda encontrada</h3><p>Ajuste os filtros e tente novamente.</p></section>
          : <div className="historico-grid">
            <section className="painel">
              <div className="tabela-scroll"><table className="tabela-historico"><thead><tr><th>Venda</th><th>Data e hora</th><th>Pagamento</th><th className="numero">Total</th><th>Detalhes</th></tr></thead><tbody>
                {vendas.map(venda => <tr key={venda.id} aria-selected={selecionada === venda.id}>
                  <td>#{venda.id}</td><td>{dataHora(venda.dataHora)}</td><td>{venda.formaPagamento}</td><td className="numero preco">{moeda(venda.valorTotal)}</td>
                  <td><button type="button" className="secundario" aria-pressed={selecionada === venda.id} onClick={() => setSelecionada(venda.id)}>Ver itens</button></td>
                </tr>)}
              </tbody></table></div>
            </section>
            {vendaSelecionada && <section className="painel detalhes-historico">
              <div className="painel-titulo"><div><h3>Venda #{vendaSelecionada.id}</h3><p>{dataHora(vendaSelecionada.dataHora)} · {vendaSelecionada.status}</p></div></div>
              <div className="resumo-pagamento-historico"><span>Pagamento <strong>{vendaSelecionada.formaPagamento}</strong></span><span>Total <strong>{moeda(vendaSelecionada.valorTotal)}</strong></span><span>Recebido <strong>{moeda(vendaSelecionada.valorPago)}</strong></span><span>Troco <strong>{moeda(vendaSelecionada.troco)}</strong></span></div>
              <div className="tabela-scroll"><table className="tabela-itens-historico"><thead><tr><th>Produto</th><th>Quantidade</th><th className="numero">Unitário</th><th className="numero">Subtotal</th></tr></thead><tbody>
                {vendaSelecionada.itens.map(item => <tr key={item.id}><td><strong>{item.descricao || 'Produto'}</strong><small className="codigo">{item.codigo || ''}</small></td><td>{quantidade(item.quantidade)}</td><td className="numero">{moeda(item.precoUnitario)}</td><td className="numero preco">{moeda(item.subtotal)}</td></tr>)}
              </tbody></table></div>
            </section>}
          </div>}
  </section>
}
