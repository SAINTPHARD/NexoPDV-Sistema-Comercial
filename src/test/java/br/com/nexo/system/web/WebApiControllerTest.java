package br.com.nexo.system.web;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebApiControllerTest {
    private final WebUsuarioDetailsService usuarios = mock(WebUsuarioDetailsService.class);
    private final ProdutoRepository produtos = mock(ProdutoRepository.class);
    private final WebApiController api = new WebApiController(usuarios, produtos);
    private final Principal sessao = () -> "caixa";

    private Produto produto() {
        Produto p = new Produto();
        p.setId(1L);
        p.setCodigoBarras("789123456");
        p.setDescricao("Produto de teste");
        p.setPrecoVenda(new BigDecimal("4.90"));
        p.setEstoqueAtual(new BigDecimal("12.125"));
        p.setPesavel(true);
        return p;
    }

    @Test void listaCatalogoAtivo() {
        when(produtos.findTop50ByAtivoTrueOrderByDescricaoAsc()).thenReturn(List.of(produto()));
        var resultado = api.produtos(sessao, "");
        assertEquals(1, resultado.size());
        assertEquals(new BigDecimal("4.90"), resultado.getFirst().precoVenda());
        assertEquals(new BigDecimal("12.125"), resultado.getFirst().estoqueAtual());
        assertTrue(resultado.getFirst().pesavel());
    }

    @Test void priorizaCodigoExato() {
        when(produtos.findByCodigoBarrasAndAtivoTrue("789123456")).thenReturn(Optional.of(produto()));
        assertEquals(1, api.produtos(sessao, "789123456").size());
        verify(produtos, never()).findTop50ByAtivoTrueAndDescricaoContainingIgnoreCaseOrAtivoTrueAndCodigoBarrasContainingOrderByDescricaoAsc(anyString(), anyString());
    }

    @Test void pesquisaPorDescricaoOuCodigoParcial() {
        when(produtos.findByCodigoBarrasAndAtivoTrue("Produto")).thenReturn(Optional.empty());
        when(produtos.findTop50ByAtivoTrueAndDescricaoContainingIgnoreCaseOrAtivoTrueAndCodigoBarrasContainingOrderByDescricaoAsc("Produto", "Produto"))
                .thenReturn(List.of(produto()));
        assertEquals("Produto de teste", api.produtos(sessao, " Produto ").getFirst().descricao());
    }

    @Test void rejeitaSessaoInvalida() {
        when(usuarios.contaAtiva("caixa")).thenThrow(new UsernameNotFoundException("invalido"));
        var erro = assertThrows(ResponseStatusException.class, () -> api.produtos(sessao, ""));
        assertEquals(401, erro.getStatusCode().value());
        verifyNoInteractions(produtos);
    }

    @Test void retornaIdentidadeSemSenha() {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setNome("Caixa");
        u.setLogin("caixa");
        u.setPerfil("OPERADOR");
        when(usuarios.contaAtiva("caixa")).thenReturn(u);
        assertEquals(new WebApiController.UsuarioDto(1L, "Caixa", "caixa", "OPERADOR"), api.me(sessao));
    }

    @Test void limitaComprimentoDaBusca() {
        var erro = assertThrows(ResponseStatusException.class, () -> api.produtos(sessao, "x".repeat(151)));
        assertEquals(400, erro.getStatusCode().value());
        verifyNoInteractions(produtos);
    }
}
