package br.com.nexo.system.web;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.service.AuthService;
import br.com.nexo.system.service.CaixaService;
import java.math.BigDecimal;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class AberturaCaixaWebIntegrationTest {
    @Autowired CaixaService caixas;
    @Autowired AuthService auth;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    @Test void aberturaConcorrenteGaranteSomenteUmTurnoEOperadorCorreto() throws Exception {
        assertEquals("nexo_db_test", jdbc.queryForObject("SELECT current_database()", String.class));
        jdbc.execute("TRUNCATE TABLE public.itens_venda, public.vendas, public.movimentacoes_caixa, public.caixa, public.produtos, public.usuarios RESTART IDENTITY CASCADE");
        var operadorA = salvar("web-a");
        var operadorB = salvar("web-b");
        auth.logout();
        var inicio = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> abrir(inicio, operadorA.getId()));
            var b = pool.submit(() -> abrir(inicio, operadorB.getId()));
            inicio.countDown();
            int sucessos = (a.get(10, TimeUnit.SECONDS) ? 1 : 0) + (b.get(10, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, sucessos);
        }
        var caixa = caixas.buscarCaixaAberto().orElseThrow();
        assertTrue(caixa.getOperadorAberturaId().equals(operadorA.getId()) || caixa.getOperadorAberturaId().equals(operadorB.getId()));
        assertEquals(new BigDecimal("25.00"), caixa.getValorInicial());
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM public.caixa WHERE status='ABERTO'", Long.class));
        assertNull(auth.getUsuarioLogado());
    }

    private boolean abrir(CountDownLatch inicio, Long operador) throws InterruptedException {
        inicio.await();
        try {
            caixas.abrirCaixa(new BigDecimal("25.00"), operador);
            return true;
        } catch (IllegalStateException erro) {
            assertEquals("Já existe um caixa aberto.", erro.getMessage());
            return false;
        }
    }

    private Usuario salvar(String login) {
        Usuario u = new Usuario(); u.setNome(login); u.setLogin(login); u.setPerfil("OPERADOR");
        u.definirSenha("senha-exclusiva-de-teste", encoder);
        return usuarios.saveAndFlush(u);
    }
}
