import React, { useEffect, useState } from 'react'
import { api } from './api.js'
import { mensagemErro, moeda } from './format.js'

const isoLocal = data => [data.getFullYear(), String(data.getMonth() + 1).padStart(2, '0'), String(data.getDate()).padStart(2, '0')].join('-')
const periodoInicial = () => {
  const hoje = new Date()
  return { inicio: isoLocal(new Date(hoje.getFullYear(), hoje.getMonth(), 1)), fim: isoLocal(hoje) }
}

export function PainelRelatorios({ sessaoEncerrada }) {
  const [periodo, setPeriodo] = useState(periodoInicial)
  const [relatorio, setRelatorio] = useState(null)
  const [estado, setEstado] = useState('carregando')
  const [erro, setErro] = useState('')

  async function carregar(filtro = periodo) {
    setEstado('carregando')
    setErro('')
    try {
      setRelatorio(await api.relatorioVendasCaixa(filtro.inicio, filtro.fim))
      setEstado('pronto')
    } catch (e) {
      if (e.status === 401) sessaoEncerrada()
      else {
        setErro(mensagemErro(e, 'operacao'))
        setEstado('erro')
      }
    }
  }

  useEffect(() => { carregar() }, [])

  function pesquisar(evento) {
    evento.preventDefault()
    carregar(periodo)
  }

  const vendas = relatorio?.vendas

  return <section className="relatorios-web" aria-label="Relatórios de vendas e caixa">
    <div className="gestao-topo"><div><h2>Relatórios de vendas e caixa</h2><p>Totais calculados no servidor a partir dos registros persistidos.</p></div></div>
    {erro && <p className="erro" role="alert">{erro}</p>}
    <section className="painel">
      <form className="filtros-historico" onSubmit={pesquisar}>
        <div><label htmlFor="relatorio-inicio">De</label><input id="relatorio-inicio" type="date" required value={periodo.inicio} onChange={e => setPeriodo({ ...periodo, inicio: e.target.value })}/></div>
        <div><label htmlFor="relatorio-fim">Até</label><input id="relatorio-fim" type="date" required value={periodo.fim} onChange={e => setPeriodo({ ...periodo, fim: e.target.value })}/></div>
        <div className="acoes-filtro-historico"><button className="principal" disabled={estado === 'carregando'}>Aplicar período</button></div>
      </form>
      <p className="resumo" role="status">{estado === 'carregando' ? 'Calculando relatório…' : estado === 'erro' ? 'Relatório indisponível' : `Período ${relatorio.inicio} a ${relatorio.fim}`}</p>
    </section>

    {estado === 'carregando' ? <section className="painel vazio"><p role="status">Carregando relatório…</p></section>
      : estado === 'erro' ? <section className="painel vazio"><button className="secundario" onClick={() => carregar()}>Tentar novamente</button></section>
        : <>
          <div className="kpis-relatorio">
            <article className="painel kpi-relatorio"><span>Vendas concluídas</span><strong>{vendas.totalVendas}</strong><small>{moeda(vendas.faturamentoTotal)} em vendas</small></article>
            <article className="painel kpi-relatorio"><span>Ticket médio</span><strong>{moeda(vendas.ticketMedio)}</strong><small>Calculado no servidor</small></article>
            <article className="painel kpi-relatorio"><span>Movimentações de caixa</span><strong>{relatorio.quantidadeMovimentacoes}</strong><small>Entradas e retiradas registradas</small></article>
            <article className="painel kpi-relatorio"><span>Suprimentos</span><strong className="entrada-dinheiro">{moeda(relatorio.totalSuprimentos)}</strong><small>Entradas de dinheiro</small></article>
            <article className="painel kpi-relatorio"><span>Sangrias</span><strong className="saida-dinheiro">{moeda(relatorio.totalSangrias)}</strong><small>Retiradas de dinheiro</small></article>
          </div>
          <div className="relatorios-tabelas">
            <section className="painel">
              <div className="painel-titulo"><div><h3>Vendas por forma de pagamento</h3><p>Somente vendas concluídas no período.</p></div></div>
              {vendas.porPagamento.length === 0 ? <div className="vazio"><p>Nenhuma venda no período.</p></div> : <div className="tabela-scroll"><table><thead><tr><th>Forma</th><th>Quantidade</th><th className="numero">Total</th></tr></thead><tbody>
                {vendas.porPagamento.map(linha => <tr key={linha.formaPagamento}><td>{linha.formaPagamento}</td><td>{linha.quantidadeVendas}</td><td className="numero preco">{moeda(linha.total)}</td></tr>)}
              </tbody></table></div>}
            </section>
            <section className="painel">
              <div className="painel-titulo"><div><h3>Movimentações por tipo</h3><p>Valores persistidos no extrato de caixa.</p></div></div>
              {relatorio.movimentacoes.length === 0 ? <div className="vazio"><p>Nenhuma movimentação no período.</p></div> : <div className="tabela-scroll"><table><thead><tr><th>Tipo</th><th>Quantidade</th><th className="numero">Total</th></tr></thead><tbody>
                {relatorio.movimentacoes.map(linha => <tr key={linha.tipo}><td>{linha.tipo === 'SUPRIMENTO' ? 'Suprimento' : linha.tipo === 'SANGRIA' ? 'Sangria' : linha.tipo}</td><td>{linha.quantidade}</td><td className={'numero ' + (linha.tipo === 'SANGRIA' ? 'saida-dinheiro' : 'entrada-dinheiro')}>{moeda(linha.total)}</td></tr>)}
              </tbody></table></div>}
            </section>
            <section className="painel">
              <div className="painel-titulo"><div><h3>Produtos por faturamento</h3><p>Até 10 produtos; somente itens concluídos não cancelados.</p></div></div>
              {vendas.topProdutos.length === 0 ? <div className="vazio"><p>Nenhum produto vendido no período.</p></div> : <div className="tabela-scroll"><table><thead><tr><th>Produto</th><th>Quantidade</th><th className="numero">Faturamento</th></tr></thead><tbody>
                {vendas.topProdutos.map(produto => <tr key={`${produto.codigoBarras || ''}-${produto.descricao}`}><td><strong>{produto.descricao}</strong><small className="codigo">{produto.codigoBarras || ''}</small></td><td>{produto.quantidadeVendida}</td><td className="numero preco">{moeda(produto.faturamento)}</td></tr>)}
              </tbody></table></div>}
            </section>
          </div>
        </>}
  </section>
}
