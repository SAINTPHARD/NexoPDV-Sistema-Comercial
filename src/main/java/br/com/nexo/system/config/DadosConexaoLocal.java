package br.com.nexo.system.config;

import java.util.Objects;

/** Dados de conexão sem credenciais secretas. */
public record DadosConexaoLocal(String servidor, int porta, String banco, String usuario) {
    public DadosConexaoLocal {
        servidor = Objects.requireNonNull(servidor).trim();
        banco = Objects.requireNonNull(banco).trim();
        usuario = Objects.requireNonNull(usuario).trim();
        if (!servidor.matches("[A-Za-z0-9][A-Za-z0-9.-]{0,252}") && !servidor.equals("::1")) {
            throw new IllegalArgumentException("Informe localhost, um IPv4 ou um nome de servidor válido.");
        }
        if (porta < 1 || porta > 65535) throw new IllegalArgumentException("Porta inválida (1–65535).");
        if (!banco.matches("[A-Za-z0-9_]{1,63}")) {
            throw new IllegalArgumentException("Use letras, dígitos e sublinhado no nome do banco (até 63 caracteres).");
        }
        if (usuario.isBlank() || usuario.length() > 63 || usuario.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Informe um usuário PostgreSQL válido.");
        }
    }

    public static DadosConexaoLocal padrao() {
        return new DadosConexaoLocal("localhost", 5432, "nexo_db", "postgres");
    }

    public boolean local() {
        return servidor.equalsIgnoreCase("localhost") || servidor.equals("127.0.0.1") || servidor.equals("::1");
    }

    public String url() {
        String host = servidor.equals("::1") ? "[::1]" : servidor;
        // Conexões remotas exigem TLS com verificação de identidade.
        return "jdbc:postgresql://" + host + ":" + porta + "/" + banco
                + "?connectTimeout=5" + (local() ? "" : "&sslmode=verify-full");
    }

    public String urlTeste() {
        return url() + "&socketTimeout=8";
    }
}
