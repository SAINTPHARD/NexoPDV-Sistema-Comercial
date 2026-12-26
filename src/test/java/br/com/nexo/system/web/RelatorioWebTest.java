package br.com.nexo.system.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.MovimentacaoCaixaRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.service.RelatorioService;
import br.com.nexo.system.service.RelatorioWebService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Cobertura isolada por mocks; estes testes não inicializam Spring nem abrem conexão JDBC. */
class RelatorioWebTest {
    @Test
    void calculaResumoPersistidoEFiltraOsDadosDoOperadorNoServidor() {
        var vendas = mock(VendaRepository.class);
        var movimentos = mock(MovimentacaoCaixaRepository.class);
        var relatorioService = new RelatorioService(vendas);
        var service = new RelatorioWebService(relatorioService, movimentos);
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 24);
        var zona = ZoneId.of("America/Sao_Paulo");
        var inicioInclusivo = inicio.atStartOfDay(zona).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var fimExclusivo = fim.plusDays(1).atStartOfDay(zona).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        when(vendas.somarFaturamento(inicioInclusivo, fimExclusivo, 7L)).thenReturn(new BigDecimal("120.00"));
        when(vendas.contarVendasConcluidas(inicioInclusivo, fimExclusivo, 7L)).thenReturn(3L);
        when(vendas.resumirPorFormaPagamento(inicioInclusivo, fimExclusivo, 7L)).thenReturn(List.of(
                new Object[] {"DINHEIRO", 2L, new BigDecimal("80.00")},
                new Object[] {"PIX", 1L, new BigDecimal("40.00")}));
        when(vendas.rankingProdutos(eq(inicioInclusivo), eq(fimExclusivo), eq(7L),
                org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        when(movimentos.resumirPorPeriodo(inicioInclusivo, fimExclusivo, 7L)).thenReturn(List.of(
                new Object[] {"SUPRIMENTO", 2L, new BigDecimal("30.00")},
                new Object[] {"SANGRIA", 1L, new BigDecimal("8.00")}));

        var resultado = service.gerar(inicio, fim, 7L);

        assertEquals(3, resultado.vendas().totalVendas());
        assertEquals(new BigDecimal("120.00"), resultado.vendas().faturamentoTotal());
        assertEquals(new BigDecimal("40.00"), resultado.vendas().ticketMedio());
        assertEquals(3, resultado.quantidadeMovimentacoes());
        assertEquals(new BigDecimal("30.00"), resultado.totalSuprimentos());
        assertEquals(new BigDecimal("8.00"), resultado.totalSangrias());
        verify(vendas).somarFaturamento(inicioInclusivo, fimExclusivo, 7L);
        verify(movimentos).resumirPorPeriodo(inicioInclusivo, fimExclusivo, 7L);
    }

    @Test
    void rejeitaPeriodoInvertidoAntesDeConsultarOsRepositorios() {
        var vendas = mock(VendaRepository.class);
        var movimentos = mock(MovimentacaoCaixaRepository.class);
        var service = new RelatorioWebService(new RelatorioService(vendas), movimentos);

        assertThrows(IllegalArgumentException.class, () -> service.gerar(
                LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 24), null));
        verifyNoInteractions(vendas, movimentos);
    }

    @Test
    void adminRecebeEscopoGlobalEOperadorRecebeSeuId() {
        var usuarios = mock(WebUsuarioDetailsService.class);
        var relatorios = mock(RelatorioWebService.class);
        var controller = new WebRelatoriosController(usuarios, relatorios);
        Usuario admin = usuario(1L, "ADMIN");
        Usuario operador = usuario(7L, "OPERADOR");
        when(usuarios.contaAtiva("admin")).thenReturn(admin);
        when(usuarios.contaAtiva("operador")).thenReturn(operador);
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        LocalDate fim = LocalDate.of(2026, 12, 24);

        controller.vendasCaixa(() -> "admin", inicio, fim);
        controller.vendasCaixa(() -> "operador", inicio, fim);

        verify(relatorios).gerar(inicio, fim, null);
        verify(relatorios).gerar(inicio, fim, 7L);
    }

    private static Usuario usuario(Long id, String perfil) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        return usuario;
    }
}
