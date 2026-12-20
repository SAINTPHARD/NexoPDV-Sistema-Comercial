package br.com.nexo.system.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;

@SpringBootTest
@ActiveProfiles("test")
class AuthServiceIntegrationTest {
    private static final String DATABASE_TESTE = "nexo_db_test";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void encerrarSessao() {
        authService.logout();
    }

    @Test
    void autenticaAdminEOperadorComHashesBcryptPersistidos() {
        verificarBancoDeTeste();
        String sufixo = UUID.randomUUID().toString().replace("-", "");
        Usuario admin = criarUsuario("admin-" + sufixo, "senha-admin", "ADMIN", true);
        Usuario operador = criarUsuario("op-" + sufixo, "senha-operador", "OPERADOR", true);

        assertTrue(admin.getSenha().startsWith("$2"));
        assertTrue(operador.getSenha().startsWith("$2"));
        assertTrue(passwordEncoder.matches("senha-admin", admin.getSenha()));
        assertTrue(passwordEncoder.matches("senha-operador", operador.getSenha()));

        assertTrue(authService.autenticar(admin.getLogin(), "senha-admin"));
        assertTrue(authService.isAdmin());
        authService.logout();
        assertTrue(authService.autenticar(operador.getLogin(), "senha-operador"));
        assertFalse(authService.isAdmin());
    }

    @Test
    void rejeitaSenhaIncorretaEUsuarioInativo() {
        verificarBancoDeTeste();
        String sufixo = UUID.randomUUID().toString().replace("-", "");
        Usuario ativo = criarUsuario("ativo-" + sufixo, "senha-correta", "OPERADOR", true);
        Usuario inativo = criarUsuario("inativo-" + sufixo, "senha-inativa", "OPERADOR", false);

        assertFalse(authService.autenticar(ativo.getLogin(), "senha-incorreta"));
        assertFalse(authService.autenticar(inativo.getLogin(), "senha-inativa"));
        assertFalse(authService.autenticar("login-inexistente-" + sufixo, "senha-correta"));
    }

    private Usuario criarUsuario(String login, String senha, String perfil, boolean ativo) {
        Usuario usuario = new Usuario();
        usuario.setNome("Usuário de integração");
        usuario.setLogin(login);
        usuario.definirSenha(senha, passwordEncoder);
        usuario.setPerfil(perfil);
        usuario.setAtivo(ativo);
        return usuarioRepository.saveAndFlush(usuario);
    }

    private void verificarBancoDeTeste() {
        assertTrue(DATABASE_TESTE.equals(jdbcTemplate.queryForObject("SELECT current_database()", String.class)),
                "Os testes integrados só podem gravar no banco nexo_db_test.");
    }
}
