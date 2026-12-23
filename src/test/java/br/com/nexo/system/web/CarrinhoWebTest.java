package br.com.nexo.system.web;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.service.CaixaService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CarrinhoWebTest {
    private final CaixaService caixas = mock(CaixaService.class);
    private final ProdutoRepository produtos = mock(ProdutoRepository.class);
    private final CarrinhoWeb carrinho = new CarrinhoWeb(caixas, produtos);
    private final Produto produto = new Produto();

    @BeforeEach void preparar() {
        abrir(10L);
        produto.setId(1L); produto.setDescricao("Arroz"); produto.setCodigoBarras("789");
        produto.setPrecoVenda(new BigDecimal("5.99")); produto.setEstoqueAtual(new BigDecimal("5.000"));
        when(produtos.findById(1L)).thenReturn(Optional.of(produto));
        when(produtos.findByCodigoBarrasAndAtivoTrue("789")).thenReturn(Optional.of(produto));
    }

    private void abrir(long id) {
        Caixa c = new Caixa(); c.setId(id);
        when(caixas.buscarCaixaAberto()).thenReturn(Optional.of(c));
    }

    @Test void adicionaPorCodigoESelecaoRemoveELimpa() {
        var a = carrinho.adicionar(1L, 10L, 0L, null, null, "2*789");
        assertEquals(new BigDecimal("11.98"), a.total());
        var b = carrinho.adicionar(1L, 10L, a.versao(), 1L, "0,500", null);
        assertEquals(new BigDecimal("14.98"), b.total());
        assertEquals(2, b.itens().size());
        var c = carrinho.remover(1L, b.versao(), a.itens().getFirst().numero());
        assertEquals(new BigDecimal("3.00"), c.total());
        var d = carrinho.limpar(1L, c.versao());
        assertTrue(d.itens().isEmpty()); assertNull(d.caixaId());
        assertEquals(new BigDecimal("0.00"), d.total());
        verify(produtos, never()).save(any());
        assertEquals(new BigDecimal("5.000"), produto.getEstoqueAtual());
    }

    @Test void bloqueiaCaixaFechadoOuDiferente() {
        when(caixas.buscarCaixaAberto()).thenReturn(Optional.empty());
        assertThrows(IllegalStateException.class, () -> carrinho.adicionar(1L, 10L, 0L, 1L, "1", null));
        abrir(11L);
        assertThrows(IllegalStateException.class, () -> carrinho.adicionar(1L, 10L, 0L, 1L, "1", null));
    }

    @Test void bloqueiaRascunhoDeTurnoAnteriorAteLimpeza() {
        var a = carrinho.adicionar(1L, 10L, 0L, 1L, "1", null);
        abrir(11L);
        var status = carrinho.consultar(1L);
        assertFalse(status.turnoValido()); assertEquals(10L, status.caixaId());
        assertThrows(IllegalStateException.class, () -> carrinho.adicionar(1L, 11L, a.versao(), 1L, "1", null));
        assertThrows(IllegalStateException.class, () -> carrinho.remover(1L, a.versao(), 1));
        var limpo = carrinho.limpar(1L, a.versao());
        assertTrue(limpo.turnoValido());
        assertEquals(11L, carrinho.adicionar(1L, 11L, limpo.versao(), 1L, "1", null).caixaId());
    }

    @Test void rejeitaVersaoAntigaESaldoInsuficiente() {
        var a = carrinho.adicionar(1L, 10L, 0L, 1L, "4", null);
        assertThrows(IllegalStateException.class, () -> carrinho.adicionar(1L, 10L, 0L, 1L, "1", null));
        assertThrows(IllegalStateException.class, () -> carrinho.adicionar(1L, 10L, a.versao(), 1L, "2", null));
        assertEquals(a, carrinho.consultar(1L));
    }

    @Test void trocaDeIdentidadeNaoReaproveitaCarrinho() {
        carrinho.adicionar(1L, 10L, 0L, 1L, "1", null);
        assertTrue(carrinho.consultar(2L).itens().isEmpty());
        assertTrue(new CarrinhoWeb(caixas, produtos).consultar(1L).itens().isEmpty());
    }
}
