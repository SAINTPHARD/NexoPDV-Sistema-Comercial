package br.com.nexo.system.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexo.system.domain.ItemVenda;
import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.ui.PdvController.ItemCupomRow;

/** Finaliza venda, atualiza estoque e grava todos os itens na mesma transação. */
@Service
public class VendaService {

    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;
    private final CaixaRepository caixaRepository;

    public VendaService(VendaRepository vendaRepository, ProdutoRepository produtoRepository,
            CaixaRepository caixaRepository) {
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
        this.caixaRepository = caixaRepository;
    }

    @Transactional(readOnly = true)
    public List<Venda> listarUltimasVendas() {
        return vendaRepository.findUltimasVendasComItens(PageRequest.of(0, 50));
    }

    @Transactional
    public Venda finalizarVenda(List<ItemCupomRow> linhas, BigDecimal valorPago,
            String formaPagamento, String cpfCliente) {
        if (linhas == null || linhas.isEmpty()) {
            throw new IllegalArgumentException("A venda precisa ter pelo menos um item.");
        }
        if (valorPago == null || valorPago.signum() < 0) {
            throw new IllegalArgumentException("Informe um valor recebido válido.");
        }
        if (formaPagamento == null || formaPagamento.isBlank()) {
            throw new IllegalArgumentException("Selecione a forma de pagamento.");
        }

        BigDecimal total = linhas.stream().map(ItemCupomRow::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal pago = valorPago.setScale(2, RoundingMode.HALF_UP);
        if (pago.compareTo(total) < 0) {
            throw new IllegalArgumentException("O valor recebido é menor que o total da venda.");
        }

        Venda venda = new Venda();
        venda.setDataHora(LocalDateTime.now());
        venda.setValorTotal(total);
        venda.setValorPago(pago);
        venda.setTroco(pago.subtract(total).setScale(2, RoundingMode.HALF_UP));
        venda.setFormaPagamento(formaPagamento.trim());
        venda.setCpfCliente(cpfCliente == null || cpfCliente.isBlank() ? null : cpfCliente.trim());
        venda.setStatus("CONCLUIDA");
        Caixa caixaAberto = caixaRepository.findFirstByStatusOrderByDataAberturaDesc("ABERTO")
                .orElseThrow(() -> new IllegalStateException("Não há caixa aberto para registrar a venda."));
        venda.setCaixaId(caixaAberto.getId());

        for (ItemCupomRow linha : linhas) {
            if (linha.quantidade() == null || linha.quantidade().signum() <= 0
                    || linha.subtotal() == null || linha.unitario() == null) {
                throw new IllegalArgumentException("Há item com quantidade ou preço inválido.");
            }
            Produto produto = produtoRepository.findById(linha.produtoId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto não encontrado: " + linha.codigo()));
            BigDecimal estoqueAtual = produto.getEstoqueAtual();
            if (estoqueAtual == null || estoqueAtual.compareTo(linha.quantidade()) < 0) {
                throw new IllegalStateException("Estoque insuficiente para: " + produto.getDescricao());
            }
            produto.setEstoqueAtual(estoqueAtual.subtract(linha.quantidade()));
            produtoRepository.save(produto);

            ItemVenda item = new ItemVenda();
            item.setProduto(produto);
            item.setQuantidade(linha.quantidade());
            item.setPrecoUnitario(linha.unitario());
            item.setSubtotal(linha.subtotal());
            venda.adicionarItem(item);
        }

        return vendaRepository.save(venda);
    }
}
