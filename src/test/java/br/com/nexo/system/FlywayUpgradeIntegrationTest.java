package br.com.nexo.system;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Exercita a atualização de uma base V6 descartável sem acessar nem limpar o banco operacional. */
@EnabledIfEnvironmentVariable(named = "NEXO_RUN_UPGRADE_TEST", matches = "true")
class FlywayUpgradeIntegrationTest {
    @Test
    void atualizaV6ParaV14PreservandoVendasEUsuarioComSenhaForte() throws Exception {
        String url = "jdbc:postgresql://localhost:5432/nexo_db_upgrade_test";
        String user = System.getenv().getOrDefault("DB_USERNAME_TEST", "postgres");
        String password = System.getenv().getOrDefault("DB_PASSWORD_TEST", "");
        try (var conn = DriverManager.getConnection(url, user, password);
                var st = conn.createStatement();
                var rs = st.executeQuery("SELECT current_database(), (SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public')")) {
            assertTrue(rs.next());
            assertEquals("nexo_db_upgrade_test", rs.getString(1));
            assertEquals(0, rs.getInt(2), "O banco de upgrade deve estar vazio e dedicado exclusivamente ao teste.");
        }

        Flyway.configure().dataSource(url, user, password).target("6").load().migrate();
        long vendaId;
        String hash = new BCryptPasswordEncoder().encode("senha-privada-de-integracao");
        try (var conn = DriverManager.getConnection(url, user, password)) {
            try (var st = conn.prepareStatement("UPDATE public.usuarios SET senha=? WHERE login='admin'")) {
                st.setString(1, hash);
                assertEquals(1, st.executeUpdate());
            }
            try (var st = conn.createStatement();
                    var rs = st.executeQuery("INSERT INTO public.caixa (valor_inicial, status) VALUES (20.00, 'FECHADO') RETURNING id")) {
                assertTrue(rs.next());
                long caixaId = rs.getLong(1);
                try (var movimento = conn.prepareStatement("INSERT INTO public.movimentacoes_caixa (caixa_id, tipo, valor) VALUES (?, 'SUPRIMENTO', 9.00)")) {
                    movimento.setLong(1, caixaId);
                    assertEquals(1, movimento.executeUpdate());
                }
                try (var venda = conn.prepareStatement("INSERT INTO public.vendas (caixa_id, valor_total, valor_pago, forma_pagamento, status) VALUES (?, 5.49, 5.49, 'DINHEIRO', 'CONCLUIDA') RETURNING id")) {
                    venda.setLong(1, caixaId);
                    try (var resultado = venda.executeQuery()) {
                        assertTrue(resultado.next());
                        vendaId = resultado.getLong(1);
                    }
                }
            }
        }

        Flyway.configure().dataSource(url, user, password).load().migrate();
        try (var conn = DriverManager.getConnection(url, user, password)) {
            try (var st = conn.prepareStatement("SELECT valor_total, operador_id, chave_finalizacao, versao_carrinho FROM public.vendas WHERE id=?")) {
                st.setLong(1, vendaId);
                try (var rs = st.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(new java.math.BigDecimal("5.49"), rs.getBigDecimal(1));
                    assertNull(rs.getObject(2), "Não inventar operador histórico.");
                    assertNull(rs.getObject(3), "Venda legada não recebe chave web inventada.");
                    assertNull(rs.getObject(4));
                }
            }
            try (var st = conn.createStatement();
                    var rs = st.executeQuery("SELECT m.valor, m.chave_operacao, c.chave_fechamento, c.versao_fechamento FROM public.movimentacoes_caixa m JOIN public.caixa c ON c.id=m.caixa_id WHERE m.valor=9.00")) {
                assertTrue(rs.next());
                assertEquals(new java.math.BigDecimal("9.00"), rs.getBigDecimal(1));
                assertNull(rs.getObject(2));
                assertNull(rs.getObject(3));
                assertNull(rs.getObject(4));
            }
            try (var st = conn.createStatement();
                    var rs = st.executeQuery("SELECT senha, ativo, redefinicao_pendente FROM public.usuarios WHERE login='admin'")) {
                assertTrue(rs.next());
                assertEquals(hash, rs.getString(1));
                assertTrue(rs.getBoolean(2));
                assertFalse(rs.getBoolean(3));
            }
            try (var st = conn.createStatement();
                    var rs = st.executeQuery("SELECT senha, ativo, redefinicao_pendente FROM public.usuarios WHERE login='caixa'")) {
                assertTrue(rs.next());
                assertEquals("{RESET_REQUIRED}", rs.getString(1));
                assertFalse(rs.getBoolean(2));
                assertTrue(rs.getBoolean(3));
            }
            try (var st = conn.createStatement();
                    var rs = st.executeQuery("SELECT cargo_funcao, contato, observacao_solicitacao, solicitacao_pendente FROM public.usuarios WHERE login='admin'")) {
                assertTrue(rs.next());
                assertNull(rs.getString(1));
                assertNull(rs.getString(2));
                assertNull(rs.getString(3));
                assertFalse(rs.getBoolean(4), "Contas existentes não viram solicitações pendentes.");
            }
        }
    }
}
