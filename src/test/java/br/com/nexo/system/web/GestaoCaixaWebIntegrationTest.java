package br.com.nexo.system.web;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.dto.FinalizacaoVenda;
import br.com.nexo.system.dto.MovimentoCaixaDto;
import br.com.nexo.system.dto.ResumoTurnoDto;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.service.AuthService;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.RegrasItemVenda;
import br.com.nexo.system.service.VendaService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class GestaoCaixaWebIntegrationTest {
    @Autowired CaixaService caixas;
    @Autowired VendaService vendas;
    @Autowired AuthService auth;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    Long turno;
    Long operador;
    Long outro;

    @BeforeEach void preparar() {
        assertEquals("nexo_db_test", jdbc.queryForObject("SELECT current_database()", String.class));
        jdbc.execute("TRUNCATE TABLE public.itens_venda, public.vendas, public.movimentacoes_caixa, public.caixa, public.produtos, public.usuarios RESTART IDENTITY CASCADE");
        auth.logout();
        operador = usuario("operador-web");
        outro = usuario("outro-web");
        turno = caixas.abrirCaixa(d("50.00"), operador).getId();
    }

    @Test void saldoFisicoSeparaTodasFormasETrocoEFechaComDivergenciaAuditada() {
        vender("DINHEIRO", "20.00");
        for (String forma : List.of("PIX", "DEBITO", "CREDITO")) vender(forma, "10.00");
        movimentar(UUID.randomUUID(), "SUPRIMENTO", "20.00");
        movimentar(UUID.randomUUID(), "SANGRIA", "5.00");
        ResumoTurnoDto previa = resumo();
        assertEquals(d("40.00"), previa.totalVendas());
        assertEquals(d("10.00"), previa.vendasDinheiro());
        assertEquals(4, previa.quantidadeVendas());
        assertEquals(4, previa.pagamentos().size());
        assertEquals(d("75.00"), previa.saldoPrevisto());
        assertEquals(2, previa.movimentacoes().size());
        UUID chave = UUID.randomUUID();
        var encerrado = caixas.fecharCaixaWeb(turno, chave, previa.versao(), d("73.00"), outro);
        assertEquals("FECHADO", encerrado.status());
        assertEquals(d("73.00"), encerrado.valorContado());
        assertEquals(d("-2.00"), encerrado.diferenca());
        assertEquals(outro, encerrado.operadorFechamentoId());
        assertEquals(operador, encerrado.operadorAberturaId());
        assertEquals(encerrado, caixas.fecharCaixaWeb(turno, chave, previa.versao(), d("73.00"), outro));
        assertEquals(encerrado, resumo());
        assertEquals(d("75.00"), jdbc.queryForObject("SELECT valor_fechamento FROM caixa WHERE id=?", BigDecimal.class, turno));
        assertNull(auth.getUsuarioLogado());
        assertTrue(caixas.buscarCaixaAberto().isEmpty());
        assertThrows(IllegalStateException.class, () -> caixas.fecharCaixaWeb(turno, chave, previa.versao(), d("74.00"), outro));
        assertThrows(IllegalStateException.class, () -> caixas.fecharCaixaWeb(turno, chave, previa.versao(), d("73.00"), operador));
    }

    @Test void sangriaExcessivaValorInvalidoETipoInvalidoNaoGravamNada() {
        vender("PIX", "10.00");
        assertThrows(IllegalArgumentException.class, () -> movimentar(UUID.randomUUID(), "SANGRIA", "50.01"));
        assertThrows(IllegalArgumentException.class, () -> movimentar(UUID.randomUUID(), "SUPRIMENTO", "0.00"));
        assertThrows(IllegalArgumentException.class, () -> movimentar(UUID.randomUUID(), "SANGRIA", "-1.00"));
        assertThrows(IllegalArgumentException.class, () -> movimentar(UUID.randomUUID(), "SUPRIMENTO", "1.001"));
        assertThrows(IllegalArgumentException.class, () -> movimentar(UUID.randomUUID(), "INVALIDO", "2.00"));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM movimentacoes_caixa", Long.class));
        assertEquals(d("50.00"), resumo().saldoPrevisto());
        assertThrows(IllegalArgumentException.class, () -> caixas.fecharCaixaWeb(turno, UUID.randomUUID(), resumo().versao(), d("-1.00"), operador));
    }

    @Test void mesmaChaveNaoRepeteMovimentoNemAlteraNovoTurno() {
        UUID chave = UUID.randomUUID();
        var movimento = movimentar(chave, "SUPRIMENTO", "12.00");
        assertEquals(movimento, movimentar(chave, "SUPRIMENTO", "12.00"));
        assertThrows(IllegalStateException.class, () -> movimentar(chave, "SUPRIMENTO", "13.00"));
        assertThrows(IllegalStateException.class, () -> caixas.registrarMovimentacaoWeb(turno, chave, "SUPRIMENTO", d("12.00"), "teste", outro));
        fechar(d("62.00"));
        Long novo = caixas.abrirCaixa(d("0.00"), outro).getId();
        assertEquals(movimento, movimentar(chave, "SUPRIMENTO", "12.00"));
        assertThrows(IllegalStateException.class, () -> movimentar(UUID.randomUUID(), "SUPRIMENTO", "12.00"));
        assertEquals(d("0.00"), caixas.consultarTurnoWeb(novo, outro).saldoPrevisto());
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM movimentacoes_caixa", Long.class));
    }

    @Test void previaObsoletaPorMovimentoOuVendaNaoFecha() {
        var previa = resumo();
        movimentar(UUID.randomUUID(), "SUPRIMENTO", "10.00");
        assertThrows(IllegalStateException.class, () -> caixas.fecharCaixaWeb(turno, UUID.randomUUID(), previa.versao(), d("50.00"), operador));
        var segunda = resumo();
        vender("CREDITO", "10.00");
        assertThrows(IllegalStateException.class, () -> caixas.fecharCaixaWeb(turno, UUID.randomUUID(), segunda.versao(), d("60.00"), operador));
        assertEquals("ABERTO", resumo().status());
        assertEquals(d("0.00"), fechar(d("60.00")).diferenca());
    }

    @Test void concorrenciaMesmaChaveRegistraApenasUmMovimento() throws Exception {
        UUID chave = UUID.randomUUID();
        CountDownLatch inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<MovimentoCaixaDto> acao = () -> { inicio.await(); return movimentar(chave, "SUPRIMENTO", "12.00"); };
            var a = pool.submit(acao); var b = pool.submit(acao); inicio.countDown();
            assertEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
        assertEquals(d("62.00"), resumo().saldoPrevisto());
        assertEquals(1, resumo().movimentacoes().size());
    }

    @Test void duasSangriasDisputandoMesmoSaldoNaoGeramSaldoNegativo() throws Exception {
        CountDownLatch inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> acao = () -> { inicio.await(); try { movimentar(UUID.randomUUID(), "SANGRIA", "40.00"); return true; } catch (IllegalArgumentException e) { return false; } };
            var a = pool.submit(acao); var b = pool.submit(acao); inicio.countDown();
            assertEquals(1, (a.get(10, TimeUnit.SECONDS) ? 1 : 0) + (b.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        assertEquals(d("10.00"), resumo().saldoPrevisto());
        assertEquals(1, resumo().movimentacoes().size());
    }

    @Test void fechamentoESuprimentoConcorrentesNaoConfirmamPreviaIncorreta() throws Exception {
        var previa = resumo();
        CountDownLatch inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { inicio.await(); try { caixas.fecharCaixaWeb(turno, UUID.randomUUID(), previa.versao(), d("50.00"), operador); return true; } catch (IllegalStateException e) { return false; } });
            var b = pool.submit(() -> { inicio.await(); try { movimentar(UUID.randomUUID(), "SUPRIMENTO", "5.00"); return true; } catch (IllegalStateException e) { return false; } });
            inicio.countDown();
            assertEquals(1, (a.get(10, TimeUnit.SECONDS) ? 1 : 0) + (b.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        var depois = resumo();
        if ("FECHADO".equals(depois.status())) { assertEquals(d("50.00"), depois.valorContado()); assertTrue(depois.movimentacoes().isEmpty()); }
        else { assertEquals(d("55.00"), depois.saldoPrevisto()); assertNull(depois.valorContado()); }
    }

    @Test void fechamentoEVendaConcorrentesNaoGravamVendaEmTurnoEncerrado() throws Exception {
        var previa = resumo();
        CountDownLatch inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { inicio.await(); try { caixas.fecharCaixaWeb(turno, UUID.randomUUID(), previa.versao(), d("50.00"), operador); return true; } catch (IllegalStateException e) { return false; } });
            var b = pool.submit(() -> { inicio.await(); try { vender("DINHEIRO", "10.00"); return true; } catch (IllegalStateException e) { return false; } });
            inicio.countDown();
            assertEquals(1, (a.get(10, TimeUnit.SECONDS) ? 1 : 0) + (b.get(10, TimeUnit.SECONDS) ? 1 : 0));
        }
        var depois = resumo();
        if ("FECHADO".equals(depois.status())) assertEquals(0, depois.quantidadeVendas());
        else assertEquals(d("60.00"), depois.saldoPrevisto());
    }

    @Test void doisFechamentosComMesmaChaveRetornamMesmoRegistro() throws Exception {
        var previa = resumo(); UUID chave = UUID.randomUUID();
        CountDownLatch inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<ResumoTurnoDto> acao = () -> { inicio.await(); return caixas.fecharCaixaWeb(turno, chave, previa.versao(), d("50.00"), operador); };
            var a = pool.submit(acao); var b = pool.submit(acao); inicio.countDown();
            assertEquals(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
        assertEquals("FECHADO", resumo().status());
        assertEquals(d("0.00"), resumo().diferenca());
    }

    private BigDecimal d(String valor) { return new BigDecimal(valor); }
    private ResumoTurnoDto resumo() { return caixas.consultarTurnoWeb(turno, operador); }
    private ResumoTurnoDto fechar(BigDecimal contado) { return caixas.fecharCaixaWeb(turno, UUID.randomUUID(), resumo().versao(), contado, operador); }
    private MovimentoCaixaDto movimentar(UUID chave, String tipo, String valor) { return caixas.registrarMovimentacaoWeb(turno, chave, tipo, d(valor), "teste", operador); }
    private Long usuario(String login) {
        Usuario u = new Usuario(); u.setLogin(login); u.setNome(login); u.setPerfil("OPERADOR");
        u.definirSenha("senha-exclusiva-gestao-teste", encoder); return usuarios.saveAndFlush(u).getId();
    }
    private void vender(String forma, String pago) {
        Produto p = new Produto(); p.setDescricao("Produto teste"); p.setCodigoBarras(UUID.randomUUID().toString()); p.setPrecoVenda(d("10.00")); p.setEstoqueAtual(d("2.000")); p = produtos.saveAndFlush(p);
        var linha = RegrasItemVenda.criarLinha(1, p, BigDecimal.ONE, List.of());
        vendas.finalizarVendaWeb(List.of(linha), new FinalizacaoVenda(UUID.randomUUID(), turno, 1L, forma, d(pago), true), operador);
    }
}
