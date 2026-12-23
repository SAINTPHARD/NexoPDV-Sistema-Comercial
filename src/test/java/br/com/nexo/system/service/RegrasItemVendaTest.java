package br.com.nexo.system.service;

import br.com.nexo.system.domain.Produto;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegrasItemVendaTest {
    Produto produto() {
        Produto p = new Produto();
        p.setId(1L); p.setDescricao("Produto"); p.setCodigoBarras("789");
        p.setPrecoVenda(new BigDecimal("5.49")); p.setEstoqueAtual(new BigDecimal("3.000"));
        return p;
    }

    @Test void interpretaMultiplicacaoComVirgula() {
        var entrada = RegrasItemVenda.interpretarCodigo("1,250*789");
        assertEquals("789", entrada.codigo());
        assertEquals(new BigDecimal("1.250"), entrada.quantidade());
        assertEquals(BigDecimal.ONE, RegrasItemVenda.interpretarCodigo("789").quantidade());
    }

    @Test void recusaQuantidadeInvalida() {
        for (String valor : List.of("0", "-1", "1,0001", "abc", "10000000", "1e1000000", "1*")) {
            assertThrows(IllegalArgumentException.class, () -> RegrasItemVenda.interpretarQuantidade(valor), valor);
        }
    }

    @Test void calculaSubtotalComArredondamentoHalfUp() {
        var linha = RegrasItemVenda.criarLinha(1, produto(), new BigDecimal("0.500"), List.of());
        assertEquals(new BigDecimal("2.75"), linha.subtotal());
        var segunda = RegrasItemVenda.criarLinha(2, produto(), new BigDecimal("0.500"), List.of(linha));
        assertEquals(new BigDecimal("5.50"), RegrasItemVenda.total(List.of(linha, segunda)));
    }

    @Test void validaEstoqueAcumuladoSemAlterarProduto() {
        Produto p = produto();
        var linha = RegrasItemVenda.criarLinha(1, p, new BigDecimal("2"), List.of());
        assertThrows(IllegalStateException.class,
                () -> RegrasItemVenda.criarLinha(2, p, new BigDecimal("1.001"), List.of(linha)));
        assertEquals(new BigDecimal("3.000"), p.getEstoqueAtual());
    }

    @Test void recusaProdutoInativoOuPrecoInvalido() {
        Produto p = produto();
        p.setAtivo(false);
        assertThrows(IllegalStateException.class, () -> RegrasItemVenda.criarLinha(1, p, BigDecimal.ONE, List.of()));
        p.setAtivo(true); p.setPrecoVenda(BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> RegrasItemVenda.criarLinha(1, p, BigDecimal.ONE, List.of()));
    }
}
