package br.com.nexo.system.service;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Cria e mantém cópias rápidas do banco PostgreSQL via pg_dump. */
@Service
public class BackupService {
    private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);
    private static final Pattern ARQUIVO_BACKUP = Pattern.compile("nexo_db_\\d{8}_\\d{6}(?:_[a-f0-9]{32})?\\.sql");
    private static final String JDBC_PREFIX = "jdbc:postgresql://";
    private static final int PORTA_PADRAO = 5432;
    private static final int LIMITE_BACKUPS = 15;
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final List<Integer> VERSOES_POSTGRESQL = List.of(18, 17, 16);

    private final String datasourceUrl;
    private final String datasourceUsername;
    private final String datasourcePassword;
    private final String diretorioConfigurado;

    public BackupService(
            @Value("${spring.datasource.url}") String datasourceUrl,
            @Value("${spring.datasource.username}") String datasourceUsername,
            @Value("${spring.datasource.password:}") String datasourcePassword,
            @Value("${nexo.backup.diretorio:backups}") String diretorioConfigurado) {
        this.datasourceUrl = datasourceUrl;
        this.datasourceUsername = datasourceUsername;
        this.datasourcePassword = datasourcePassword;
        this.diretorioConfigurado = diretorioConfigurado;
    }

    /** Gera um dump SQL UTF-8 e conserva os quinze backups mais recentes. */
    public Path gerarBackupBanco() throws IOException {
        DadosConexao conexao = extrairDadosConexao();
        Path diretorioBackups = Path.of(diretorioConfigurado).toAbsolutePath().normalize();
        Files.createDirectories(diretorioBackups);

        Path arquivo = diretorioBackups.resolve("nexo_db_"
                + LocalDateTime.now().format(FORMATO_DATA) + "_"
                + UUID.randomUUID().toString().replace("-", "") + ".sql");
        Path temporario = Files.createTempFile(diretorioBackups, ".nexo-", ".partial");
        Path log = Files.createTempFile(diretorioBackups, ".nexo-", ".log");
        try {
            List<String> comando = List.of(
                    localizarPgDump().toString(),
                    "--host=" + conexao.host(),
                    "--port=" + conexao.porta(),
                    "--username=" + datasourceUsername,
                    "--dbname=" + conexao.banco(),
                    "--no-password",
                    "--format=plain",
                    "--encoding=UTF8",
                    "--file=" + temporario);
            ProcessBuilder processBuilder = new ProcessBuilder(comando)
                    .redirectErrorStream(true).redirectOutput(log.toFile());
            processBuilder.environment().put("PGPASSWORD", datasourcePassword);
            // O assistente exige TLS verificado para acesso remoto, inclusive no pg_dump.
            String query = URI.create(datasourceUrl.substring("jdbc:".length())).getRawQuery();
            if (query != null && java.util.Arrays.asList(query.split("&")).contains("sslmode=verify-full")) {
                processBuilder.environment().put("PGSSLMODE", "verify-full");
            }
            Process processo = processBuilder.start();
            int codigoSaida = aguardarProcesso(processo);
            if (codigoSaida != 0 || Files.size(temporario) == 0) {
                throw new IOException("pg_dump não concluiu um dump válido (código " + codigoSaida + ").");
            }
            try {
                Files.move(temporario, arquivo, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException erro) {
                Files.move(temporario, arquivo);
            }
            try {
                manterBackupsRecentes(diretorioBackups);
            } catch (IOException erro) {
                LOG.warn("Backup criado; não foi possível aplicar a retenção.", erro);
            }
            return arquivo;
        } finally {
            limparTemporario(temporario);
            limparTemporario(log);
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
        String host = uri.getHost();
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        return new DadosConexao(host, porta, banco);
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
            if (!processo.waitFor(120, TimeUnit.SECONDS)) {
                processo.destroyForcibly();
                throw new IOException("Tempo limite de geração do backup excedido.");
            }
            return processo.exitValue();
        } catch (InterruptedException erro) {
            processo.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("A geração do backup foi interrompida.", erro);
        }
    }

    private void limparTemporario(Path path) {
        try { Files.deleteIfExists(path); }
        catch (IOException erro) { LOG.warn("Não foi possível limpar arquivo temporário de backup.", erro); }
    }

    static boolean arquivoGerenciado(Path path) {
        return ARQUIVO_BACKUP.matcher(path.getFileName().toString()).matches();
    }

    private void manterBackupsRecentes(Path diretorioBackups) throws IOException {
        List<Path> backups;
        try (Stream<Path> arquivos = Files.list(diretorioBackups)) {
            backups = arquivos
                    .filter(Files::isRegularFile)
                    .filter(BackupService::arquivoGerenciado)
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
