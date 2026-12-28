package br.com.nexo.system.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.nexo.system.domain.ItemVenda;
import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.service.AuthService;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.VendaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

/** Testes isolados com mocks; não iniciam Spring nem conectam a banco de dados. */
class VendaHistoricoWebTest {
    private final VendaRepository vendas = mock(VendaRepository.class);
    private final VendaService service = new VendaService(vendas, mock(ProdutoRepository.class),
            mock(CaixaRepository.class), mock(AuthService.class));

    @Test
    void filtraNoRepositorioPorIdPeriodoOperadorELimite() {
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 24);
        Venda venda = vendaDeTeste();
        var zona = ZoneId.of("America/Sao_Paulo");
        var inicioUtc = inicio.atStartOfDay(zona).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var fimUtc = fim.plusDays(1).atStartOfDay(zona).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        when(vendas.findIdsHistoricoWeb(eq(18L), eq(inicioUtc),
                eq(fimUtc), eq(7L), eq(PageRequest.of(0, 50))))
                .thenReturn(List.of(18L));
        when(vendas.findVendasComItens(List.of(18L))).thenReturn(List.of(venda));

        var resultado = service.listarHistoricoWeb(18L, inicio, fim, 7L);

        assertEquals(1, resultado.size());
        assertEquals(18L, resultado.getFirst().id());
        assertEquals(new BigDecimal("42.00"), resultado.getFirst().valorTotal());
        assertEquals("Produto teste", resultado.getFirst().itens().getFirst().descricao());
        var campos = java.util.Arrays.stream(br.com.nexo.system.dto.VendaHistoricoDto.class.getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName).toList();
        assertFalse(campos.contains("cpfCliente"));
        assertFalse(campos.contains("operadorId"));
        assertFalse(campos.contains("operadorNome"));
        verify(vendas).findIdsHistoricoWeb(18L, inicioUtc, fimUtc,
                7L, PageRequest.of(0, 50));
    }

    @Test
    void rejeitaPeriodoInvertidoAntesDeConsultarRepositorio() {
        var erro = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.listarHistoricoWeb(null, LocalDate.of(2026, 12, 25),
                        LocalDate.of(2026, 12, 24), null));
        assertEquals("A data inicial não pode ser posterior à data final.", erro.getMessage());
    }

    @Test
    void operadorConsultaApenasAsPropriasVendasEAdminPodeConsultarTodas() {
        var detalhes = mock(VendaService.class);
        var usuarios = mock(WebUsuarioDetailsService.class);
        var controller = new WebOperacaoController(usuarios, mock(UsuarioRepository.class), mock(CaixaService.class),
                mock(CarrinhoWeb.class), detalhes);
        Usuario operador = usuario(7L, "OPERADOR");
        Usuario admin = usuario(1L, "ADMIN");
        when(usuarios.contaAtiva("operador")).thenReturn(operador);
        when(usuarios.contaAtiva("admin")).thenReturn(admin);
        when(detalhes.listarHistoricoWeb(null, null, null, 7L)).thenReturn(List.of());
        when(detalhes.listarHistoricoWeb(null, null, null, null)).thenReturn(List.of());

        controller.historicoVendas(() -> "operador", null, null, null);
        controller.historicoVendas(() -> "admin", null, null, null);

        verify(detalhes).listarHistoricoWeb(null, null, null, 7L);
        verify(detalhes).listarHistoricoWeb(null, null, null, null);
    }

    @Test
    void dtoDoCaixaIncluiNomeDeQuemAbriuOTurno() {
        var detalhes = mock(WebUsuarioDetailsService.class);
        var cadastro = mock(UsuarioRepository.class);
        var caixas = mock(CaixaService.class);
        var controller = new WebOperacaoController(detalhes, cadastro, caixas,
                mock(CarrinhoWeb.class), mock(VendaService.class));
        Usuario logado = usuario(9L, "OPERADOR");
        when(detalhes.contaAtiva("logado")).thenReturn(logado);

        Caixa caixa = new Caixa();
        caixa.setId(12L);
        caixa.setStatus("ABERTO");
        caixa.setOperadorAberturaId(7L);
        when(caixas.buscarCaixaAberto()).thenReturn(Optional.of(caixa));
        Usuario operadorAbertura = usuario(7L, "OPERADOR");
        operadorAbertura.setNome("Joana Silva");
        when(cadastro.findById(7L)).thenReturn(Optional.of(operadorAbertura));

        var dto = controller.caixa(() -> "logado");

        assertEquals("Joana Silva", dto.operadorAberturaNome());
    }

    private static Usuario usuario(Long id, String perfil) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        return usuario;
    }

    private static Venda vendaDeTeste() {
        Venda venda = new Venda();
        venda.setId(18L);
        venda.setDataHora(LocalDate.of(2026, 12, 10).atTime(10, 30));
        venda.setStatus("CONCLUIDA");
        venda.setFormaPagamento("DINHEIRO");
        venda.setValorTotal(new BigDecimal("42.00"));
        venda.setValorPago(new BigDecimal("50.00"));
        venda.setTroco(new BigDecimal("8.00"));
        venda.setCpfCliente("11122233344");
        venda.registrarOperador(usuario(7L, "OPERADOR"));
        ItemVenda item = new ItemVenda();
        item.setId(2L);
        Produto produto = new Produto();
        produto.setCodigoBarras("7890000000001");
        produto.setDescricao("Produto teste");
        item.registrarProduto(produto);
        item.setQuantidade(new BigDecimal("2.000"));
        item.setPrecoUnitario(new BigDecimal("21.00"));
        item.setSubtotal(new BigDecimal("42.00"));
        venda.adicionarItem(item);
        return venda;
    }
}
