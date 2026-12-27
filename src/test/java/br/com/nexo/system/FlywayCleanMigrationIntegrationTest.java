package br.com.nexo.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
class FlywayCleanMigrationIntegrationTest {
    private static final Set<String> DATABASES_TESTE_PERMITIDOS = Set.of("nexo_db_teste");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void configurarBancoDeMigracao(DynamicPropertyRegistry registry) {
        String database = System.getenv().getOrDefault("NEXO_MIGRATION_VALIDATION_DB", "nexo_db_teste");
        if (!DATABASES_TESTE_PERMITIDOS.contains(database)) {
            throw new IllegalArgumentException("Banco de validação não permitido: " + database);
        }
        String port = System.getenv().getOrDefault("NEXO_MIGRATION_VALIDATION_PORT", "5432");
        int portNumber;
        try {
            portNumber = Integer.parseInt(port);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Porta PostgreSQL de validação inválida.", error);
        }
        if (portNumber < 1 || portNumber > 65535) {
            throw new IllegalArgumentException("Porta PostgreSQL de validação fora do intervalo permitido.");
        }
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:" + portNumber + "/" + database);
    }

    @Test
    void migrationsCriamSchemaCanonicoEPerfilAdmin() {
        String databaseAtual = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        assertTrue(DATABASES_TESTE_PERMITIDOS.contains(databaseAtual),
                "A validação de migrations não pode acessar o banco operacional.");

        List<String> tabelas = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE'",
                String.class);
        assertTrue(tabelas.containsAll(Set.of("usuarios", "produtos", "vendas", "itens_venda", "caixa",
                "movimentacoes_caixa", "flyway_schema_history")));
        assertFalse(tabelas.contains("caixas"), "A tabela legada caixas deve ser removida.");
        assertEquals(1, tabelas.stream().filter(tabela -> tabela.equals("caixa") || tabela.equals("caixas")).count());

        Integer fkCanonica = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.key_column_usage fk
                JOIN information_schema.constraint_column_usage alvo
                  ON alvo.constraint_catalog = fk.constraint_catalog
                 AND alvo.constraint_schema = fk.constraint_schema
                 AND alvo.constraint_name = fk.constraint_name
                WHERE fk.table_schema = 'public'
                  AND fk.table_name = 'vendas'
                  AND fk.column_name = 'caixa_id'
                  AND alvo.table_schema = 'public'
                  AND alvo.table_name = 'caixa'
                  AND alvo.column_name = 'id'
                """, Integer.class);
        assertEquals(1, fkCanonica, "vendas.caixa_id deve referenciar public.caixa(id).");

        String perfilAdmin = jdbcTemplate.queryForObject(
                "SELECT perfil FROM public.usuarios WHERE LOWER(login) = 'admin'", String.class);
        assertEquals("ADMIN", perfilAdmin);

        String ultimaMigration = jdbcTemplate.queryForObject(
                "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1",
                String.class);
        assertEquals("14", ultimaMigration);
        assertFalse(jdbcTemplate.queryForObject("SELECT solicitacao_pendente FROM public.usuarios WHERE LOWER(login) = 'admin'", Boolean.class));
        assertNull(jdbcTemplate.queryForObject("SELECT cargo_funcao FROM public.usuarios WHERE LOWER(login) = 'admin'", String.class));
        assertTrue(jdbcTemplate.queryForObject("SELECT redefinicao_pendente FROM public.usuarios WHERE LOWER(login) = 'admin'", Boolean.class));
        assertFalse(jdbcTemplate.queryForObject("SELECT ativo FROM public.usuarios WHERE LOWER(login) = 'admin'", Boolean.class));
    }
}
