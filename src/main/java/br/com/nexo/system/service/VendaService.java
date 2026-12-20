package br.com.nexo.system.service;

import br.com.nexo.system.domain.*;
import br.com.nexo.system.dto.ItemCupomRow;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.VendaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aplica as invariantes da venda e grava estoque e itens na mesma transação. */
@Service
public class VendaService {
    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;
    private final CaixaRepository caixaRepository;
    private final AuthService authService;

    public VendaService(VendaRepository vendaRepository, ProdutoRepository produtoRepository,
            CaixaRepository caixaRepository, AuthService authService) {
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
        this.caixaRepository = caixaRepository;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public List<Venda> listarUltimasVendas() {
        var ids = vendaRepository.findIdsUltimasVendas(PageRequest.of(0, 50));
        return ids.isEmpty() ? List.of() : vendaRepository.findVendasComItens(ids);
    }

    @Transactional
    public Venda finalizarVenda(List<ItemCupomRow> linhas, BigDecimal valorPago,
            String formaPagamento, String cpfCliente) {
        if (linhas == null || linhas.isEmpty()) throw new IllegalArgumentException("A venda precisa ter pelo menos um item.");
        FormaPagamento pagamento = FormaPagamento.de(formaPagamento);
        BigDecimal pago = valorExato(valorPago, 2, 10, "Valor recebido");
        if (pago.signum() < 0) throw new IllegalArgumentException("Informe um valor recebido válido.");
        String documento = normalizarDocumento(cpfCliente);
        Usuario operador = authService.exigirUsuarioLogado();

        // Serializa finalização, fechamento e movimentações do mesmo turno.
        Caixa caixa = caixaRepository.bloquearCaixaAberto()
                .orElseThrow(() -> new IllegalStateException("Não há caixa aberto para registrar a venda."));
        Venda venda = new Venda();
        venda.setDataHora(LocalDateTime.now());
        venda.setCaixaId(caixa.getId());
        venda.setFormaPagamento(pagamento.descricao());
        venda.setCpfCliente(documento);
        venda.setStatus("CONCLUIDA");
        venda.registrarOperador(operador);

        BigDecimal total = BigDecimal.ZERO;
        for (ItemCupomRow linha : linhas) {
            if (linha == null || linha.produtoId() == null) throw new IllegalArgumentException("Produto inválido.");
            BigDecimal quantidade = valorExato(linha.quantidade(), 3, 10, "Quantidade");
            if (quantidade.signum() <= 0) throw new IllegalArgumentException("A quantidade deve ser maior que zero.");
            Produto produto = produtoRepository.bloquearPorId(linha.produtoId())
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
            if (!Boolean.TRUE.equals(produto.getAtivo())) throw new IllegalStateException("Produto inativo: " + produto.getDescricao());
            BigDecimal preco = valorExato(produto.getPrecoVenda(), 2, 10, "Preço do produto");
            if (preco.signum() <= 0) throw new IllegalArgumentException("Preço inválido.");
            if (linha.unitario() == null || preco.compareTo(linha.unitario()) != 0) {
                throw new IllegalStateException("Preço atualizado. Remova e adicione novamente: " + produto.getDescricao());
            }
            BigDecimal subtotal = valorExato(preco.multiply(quantidade).setScale(2, RoundingMode.HALF_UP), 2, 10, "Subtotal");
            if (linha.subtotal() == null || subtotal.compareTo(linha.subtotal()) != 0) {
                throw new IllegalArgumentException("Subtotal incompatível com o preço e a quantidade.");
            }

            BigDecimal estoque = produto.getEstoqueAtual();
            if (estoque == null || estoque.compareTo(quantidade) < 0) {
                throw new IllegalStateException("Estoque insuficiente para: " + produto.getDescricao());
            }
            produto.setEstoqueAtual(estoque.subtract(quantidade));

            ItemVenda item = new ItemVenda();
            item.setProduto(produto);
            item.registrarProduto(produto);
            item.setQuantidade(quantidade);
            item.setPrecoUnitario(preco);
            item.setSubtotal(subtotal);
            venda.adicionarItem(item);
            total = total.add(subtotal);
        }

        total = valorExato(total, 2, 10, "Total da venda");
        if (pago.compareTo(total) < 0) throw new IllegalArgumentException("O valor recebido é menor que o total da venda.");
        if (pagamento != FormaPagamento.DINHEIRO && pago.compareTo(total) != 0) {
            throw new IllegalArgumentException("PIX e cartão devem ter valor igual ao total, sem troco.");
        }
        venda.setValorTotal(total);
        venda.setValorPago(pago);
        venda.setTroco(pago.subtract(total));
        return vendaRepository.save(venda);
    }

    private static BigDecimal valorExato(BigDecimal valor, int escala, int precisao, String campo) {
        if (valor == null) throw new IllegalArgumentException(campo + " obrigatório.");
        try {
            BigDecimal normalizado = valor.setScale(escala, RoundingMode.UNNECESSARY);
            if (normalizado.precision() > precisao) throw new ArithmeticException();
            return normalizado;
        } catch (ArithmeticException erro) {
            throw new IllegalArgumentException(campo + " excede a precisão permitida.");
        }
    }

    private static String normalizarDocumento(String documento) {
        if (documento == null || documento.isBlank()) return null;
        String digitos = documento.trim().replaceAll("[.\\-/\\s]", "");
        if (!digitos.matches("\\d{11}|\\d{14}")) {
            throw new IllegalArgumentException("Informe CPF (11 dígitos) ou CNPJ (14 dígitos).");
        }
        return digitos;
    }
}
