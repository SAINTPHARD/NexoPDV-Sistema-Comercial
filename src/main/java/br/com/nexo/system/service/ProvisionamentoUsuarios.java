package br.com.nexo.system.service;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Permite configurar contas iniciais sem incluir senhas reais no repositório. */
@Component
@Profile("!test")
public class ProvisionamentoUsuarios implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(ProvisionamentoUsuarios.class);
    private final UsuarioRepository repository;
    private final PasswordEncoder encoder;
    private final String senhaAdmin;
    private final String senhaOperador;

    public ProvisionamentoUsuarios(UsuarioRepository repository, PasswordEncoder encoder,
            @Value("${NEXO_ADMIN_INITIAL_PASSWORD:}") String senhaAdmin,
            @Value("${NEXO_OPERATOR_INITIAL_PASSWORD:}") String senhaOperador) {
        this.repository = repository;
        this.encoder = encoder;
        this.senhaAdmin = senhaAdmin;
        this.senhaOperador = senhaOperador;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean iguais = senhaForte(senhaAdmin) && senhaAdmin.equals(senhaOperador);
        if (iguais) LOG.warn("As duas contas iniciais devem usar senhas distintas.");
        configurar("admin", iguais ? "" : senhaAdmin, "NEXO_ADMIN_INITIAL_PASSWORD");
        configurar("caixa", iguais ? "" : senhaOperador, "NEXO_OPERATOR_INITIAL_PASSWORD");
    }

    private void configurar(String login, String senhaInicial, String variavel) {
        repository.findByLoginIgnoreCase(login).ifPresent(usuario -> {
            // Também protege bases em que uma senha de demonstração já havia sido convertida para BCrypt.
            if (!usuario.isRedefinicaoPendente() && senhaDemonstracao(usuario)) {
                usuario.exigirRedefinicao();
            }
            if (!usuario.isRedefinicaoPendente()) return;
            if (senhaForte(senhaInicial)) {
                usuario.concluirRedefinicao(senhaInicial, encoder);
                repository.save(usuario);
                LOG.info("Credencial inicial configurada para uma conta pendente.");
            } else {
                repository.save(usuario);
                LOG.warn("Conta inicial bloqueada. Configure {} com uma senha exclusiva forte e reinicie.", variavel);
            }
        });
    }

    private boolean senhaDemonstracao(Usuario usuario) {
        String hash = usuario.getSenha();
        return hash != null && hash.startsWith("$2")
                && List.of("1234", "admin").stream().anyMatch(s -> encoder.matches(s, hash));
    }

    static boolean senhaForte(String senha) {
        // BCrypt aceita no máximo 72 bytes; evita truncamento e credenciais de exemplo.
        return senha != null && !senha.isBlank() && senha.length() >= 12
                && senha.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
                && !senha.equalsIgnoreCase("SUA_SENHA_FORTE");
    }
}
