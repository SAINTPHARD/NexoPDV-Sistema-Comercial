package br.com.nexo.system.config;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/** Persiste preferências do terminal; nenhuma senha de operador é guardada em disco. */
public final class ConfiguracaoLocal {
    public interface Cofre {
        boolean disponivel();
        String proteger(String segredo, DadosConexaoLocal dados) throws IOException;
        String recuperar(String protegido, DadosConexaoLocal dados) throws IOException;
    }

    public record Salva(DadosConexaoLocal dados, String senhaProtegida) {
        public boolean temSenha() { return senhaProtegida != null && !senhaProtegida.isBlank(); }
        @Override public String toString() { return "ConfiguracaoLocal.Salva[" + dados + "]"; }
    }

    private final Path arquivo;
    private final Cofre cofre;

    public ConfiguracaoLocal(Path arquivo, Cofre cofre) {
        this.arquivo = arquivo.toAbsolutePath().normalize();
        this.cofre = cofre;
    }

    public static Path diretorioDados() {
        String local = System.getenv("LOCALAPPDATA");
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")
                && local != null && !local.isBlank()) {
            return Path.of(local, "NexoPDVData");
        }
        return Path.of(System.getProperty("user.home"), ".nexopdv");
    }

    public static ConfiguracaoLocal doUsuario() {
        return new ConfiguracaoLocal(diretorioDados().resolve("configuracao.properties"), new CofreDpapi());
    }

    public boolean podeLembrarSenha() { return cofre.disponivel(); }

    public Optional<Salva> carregar() throws IOException {
        if (!Files.exists(arquivo)) return Optional.empty();
        Properties p = new Properties();
        try (var entrada = Files.newInputStream(arquivo)) {
            p.load(entrada);
            if (!"1".equals(p.getProperty("versao"))) throw new IOException("Formato de configuração inválido.");
            var dados = new DadosConexaoLocal(p.getProperty("servidor"), Integer.parseInt(p.getProperty("porta")),
                    p.getProperty("banco"), p.getProperty("usuario"));
            return Optional.of(new Salva(dados, p.getProperty("senha.dpapi", "")));
        } catch (IllegalArgumentException | NullPointerException erro) {
            throw new IOException("Configuração local inválida.", erro);
        }
    }

    public String recuperarSenha(Salva salva) throws IOException {
        if (!salva.temSenha()) throw new IOException("Senha não armazenada.");
        if (!cofre.disponivel()) throw new IOException("Proteção de senha indisponível neste sistema.");
        return cofre.recuperar(salva.senhaProtegida(), salva.dados());
    }

    public void salvar(DadosConexaoLocal dados, String senha, boolean lembrar) throws IOException {
        Properties p = new Properties();
        p.setProperty("versao", "1");
        p.setProperty("servidor", dados.servidor());
        p.setProperty("porta", String.valueOf(dados.porta()));
        p.setProperty("banco", dados.banco());
        p.setProperty("usuario", dados.usuario());
        if (lembrar) {
            if (!cofre.disponivel()) throw new IOException("Proteção de senha indisponível neste sistema.");
            p.setProperty("senha.dpapi", cofre.proteger(senha, dados));
        }
        // Cria um novo documento, eliminando a credencial antiga quando "lembrar" for desmarcado.
        Files.createDirectories(arquivo.getParent());
        Path tmp = Files.createTempFile(arquivo.getParent(), ".config-", ".tmp");
        try {
            try (var saida = Files.newOutputStream(tmp)) {
                p.store(saida, "Nexo PDV - configuracao do terminal");
            }
            try {
                Files.move(tmp, arquivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException erro) {
                Files.move(tmp, arquivo, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
