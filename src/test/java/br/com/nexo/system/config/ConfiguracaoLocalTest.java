package br.com.nexo.system.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ConfiguracaoLocalTest {
    @TempDir Path pasta;
    private final DadosConexaoLocal banco = new DadosConexaoLocal("localhost", 5432, "nexo_homolog", "nexo_app");

    // Dublê de cofre; os testes de persistência não dependem de bibliotecas nativas.
    private ConfiguracaoLocal.Cofre cofre = new ConfiguracaoLocal.Cofre() {
        @Override public boolean disponivel() { return true; }
        @Override public String proteger(String senha, DadosConexaoLocal dados) { return "blob-protegido"; }
        @Override public String recuperar(String blob, DadosConexaoLocal dados) { return "senha-ficticia-apenas-teste"; }
    };

    @Test void salvaSemTextoClaroERemoveSenhaAntigaAoDesmarcar() throws IOException {
        Path arquivo = pasta.resolve("configuracao.properties");
        var store = new ConfiguracaoLocal(arquivo, cofre);
        assertTrue(store.carregar().isEmpty());
        String senha = "senha-ficticia-apenas-teste";
        store.salvar(banco, senha, true);
        assertFalse(Files.readString(arquivo).contains(senha));
        var salva = store.carregar().orElseThrow();
        assertEquals(banco, salva.dados());
        assertTrue(salva.temSenha());
        assertEquals(senha, store.recuperarSenha(salva));
        store.salvar(banco, senha, false);
        assertFalse(store.carregar().orElseThrow().temSenha());
        assertFalse(Files.readString(arquivo).contains("senha.dpapi"));
    }

    @Test void falhaDeProtecaoNaoSobrescreveConfiguracaoAnterior() throws IOException {
        Path arquivo = pasta.resolve("configuracao.properties");
        var store = new ConfiguracaoLocal(arquivo, cofre);
        store.salvar(banco, "senha-ficticia", false);
        String antes = Files.readString(arquivo);
        var indisponivel = new ConfiguracaoLocal.Cofre() {
            @Override public boolean disponivel() { return false; }
            @Override public String proteger(String senha, DadosConexaoLocal dados) { throw new AssertionError(); }
            @Override public String recuperar(String blob, DadosConexaoLocal dados) { throw new AssertionError(); }
        };
        var semCofre = new ConfiguracaoLocal(arquivo, indisponivel);
        assertThrows(IOException.class, () -> semCofre.salvar(banco, "senha-ficticia", true));
        assertEquals(antes, Files.readString(arquivo));
    }

    @Test void rejeitaConfiguracaoCorrompidaEParametrosInjetados() throws IOException {
        Path arquivo = pasta.resolve("configuracao.properties");
        Files.writeString(arquivo, "versao=1\nporta=abc\n");
        assertThrows(IOException.class, () -> new ConfiguracaoLocal(arquivo, cofre).carregar());
        assertThrows(IllegalArgumentException.class, () -> new DadosConexaoLocal("host?sslmode=disable", 5432, "db", "user"));
        assertThrows(IllegalArgumentException.class, () -> new DadosConexaoLocal("localhost", 0, "db", "user"));
        assertThrows(IllegalArgumentException.class, () -> new DadosConexaoLocal("localhost", 5432, "db?user=x", "user"));
        assertFalse(banco.url().contains("sslmode"));
        assertTrue(new DadosConexaoLocal("db.exemplo.test", 5432, "db", "user").url().contains("sslmode=verify-full"));
    }

    @Test @EnabledOnOs(OS.WINDOWS)
    void dpapiProtegeERecuperaSenhaNoPerfilWindows() throws IOException {
        var cofreWindows = new CofreDpapi();
        String senha = "senha-ficticia-UTF8-çã";
        String protegida = cofreWindows.proteger(senha, banco);
        assertNotEquals(senha, protegida);
        assertEquals(senha, cofreWindows.recuperar(protegida, banco));
        var outroBanco = new DadosConexaoLocal("localhost", 5432, "outro_banco", "nexo_app");
        assertThrows(IOException.class, () -> cofreWindows.recuperar(protegida, outroBanco));
        assertThrows(IOException.class, () -> cofreWindows.recuperar("invalida", banco));
    }
}
