package br.com.nexo.system.service;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Cria e mantém cópias rápidas do banco PostgreSQL via pg_dump. */
@Service
public class BackupService {
    private static final String JDBC_PREFIX = "jdbc:postgresql://";
    private static final int PORTA_PADRAO = 5432;
    private static final int LIMITE_BACKUPS = 15;
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final List<Integer> VERSOES_POSTGRESQL = List.of(18, 17, 16);

    private final String datasourceUrl;
    private final String datasourceUsername;
    private final String datasourcePassword;

    public BackupService(
            @Value("${spring.datasource.url}") String datasourceUrl,
            @Value("${spring.datasource.username}") String datasourceUsername,
            @Value("${spring.datasource.password:}") String datasourcePassword) {
        this.datasourceUrl = datasourceUrl;
        this.datasourceUsername = datasourceUsername;
        this.datasourcePassword = datasourcePassword;
    }

    /** Gera um dump SQL UTF-8 e conserva os quinze backups mais recentes. */
    public Path gerarBackupBanco() throws IOException {
        DadosConexao conexao = extrairDadosConexao();
        Path diretorioBackups = Path.of("backups").toAbsolutePath().normalize();
        Files.createDirectories(diretorioBackups);

        Path arquivo = diretorioBackups.resolve("nexo_db_"
                + LocalDateTime.now().format(FORMATO_DATA) + ".sql");
        List<String> comando = List.of(
                localizarPgDump().toString(),
                "--host=" + conexao.host(),
                "--port=" + conexao.porta(),
                "--username=" + datasourceUsername,
                "--dbname=" + conexao.banco(),
                "--format=plain",
                "--encoding=UTF8",
                "--file=" + arquivo);

        ProcessBuilder processBuilder = new ProcessBuilder(comando).redirectErrorStream(true);
        Map<String, String> ambiente = processBuilder.environment();
        ambiente.put("PGPASSWORD", datasourcePassword);

        try {
            Process processo = processBuilder.start();
            byte[] saida = processo.getInputStream().readAllBytes();
            int codigoSaida = aguardarProcesso(processo);
            if (codigoSaida != 0) {
                throw new IOException("pg_dump falhou (código " + codigoSaida + "): "
                        + new String(saida, StandardCharsets.UTF_8).trim());
            }
            manterBackupsRecentes(diretorioBackups);
            return arquivo;
        } catch (IOException | RuntimeException erro) {
            Files.deleteIfExists(arquivo);
            throw erro;
        }
    }

    private DadosConexao extrairDadosConexao() {
        if (datasourceUrl == null || !datasourceUrl.startsWith(JDBC_PREFIX)) {
            throw new IllegalArgumentException("A URL do datasource deve usar jdbc:postgresql://.");
        }

        URI uri = URI.create(datasourceUrl.substring("jdbc:".length()));
        String caminhoBanco = uri.getPath();
        String banco = caminhoBanco == null ? "" : caminhoBanco.replaceFirst("^/", "");
        if (uri.getHost() == null || banco.isBlank() || banco.contains("/")) {
            throw new IllegalArgumentException("A URL JDBC deve informar host e nome do banco.");
        }
        int porta = uri.getPort() == -1 ? PORTA_PADRAO : uri.getPort();
        return new DadosConexao(uri.getHost(), porta, banco);
    }

    private Path localizarPgDump() throws IOException {
        String executavel = System.getProperty("os.name", "").toLowerCase().contains("win")
                ? "pg_dump.exe" : "pg_dump";
        String caminho = System.getenv("PATH");
        if (caminho != null) {
            for (String diretorio : caminho.split(java.util.regex.Pattern.quote(System.getProperty("path.separator")))) {
                Path candidato = Path.of(diretorio).resolve(executavel);
                if (Files.isRegularFile(candidato)) {
                    return candidato.toAbsolutePath();
                }
            }
        }

        if (executavel.endsWith(".exe")) {
            for (int versao : VERSOES_POSTGRESQL) {
                Path candidato = Path.of("C:", "Program Files", "PostgreSQL", String.valueOf(versao), "bin", executavel);
                if (Files.isRegularFile(candidato)) {
                    return candidato;
                }
            }
        }
        throw new IOException("pg_dump não foi encontrado no PATH nem nas instalações padrão do PostgreSQL 18, 17 ou 16.");
    }

    private int aguardarProcesso(Process processo) throws IOException {
        try {
            return processo.waitFor();
        } catch (InterruptedException erro) {
            processo.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("A geração do backup foi interrompida.", erro);
        }
    }

    private void manterBackupsRecentes(Path diretorioBackups) throws IOException {
        List<Path> backups;
        try (Stream<Path> arquivos = Files.list(diretorioBackups)) {
            backups = arquivos
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".sql"))
                    .sorted(Comparator.comparing(this::ultimaModificacao).reversed())
                    .toList();
        }

        for (Path antigo : backups.stream().skip(LIMITE_BACKUPS).toList()) {
            Files.deleteIfExists(antigo);
        }
    }

    private java.time.Instant ultimaModificacao(Path arquivo) {
        try {
            return Files.getLastModifiedTime(arquivo).toInstant();
        } catch (IOException erro) {
            return java.time.Instant.EPOCH;
        }
    }

    private record DadosConexao(String host, int porta, String banco) { }
}
