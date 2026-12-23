package br.com.nexo.system.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;

/** Mantém a sessão do operador e valida credenciais de acesso. */
@Service
public class AuthService {
    private static final String PERFIL_ADMIN = "ADMIN";
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private volatile Usuario usuarioLogado;

    public AuthService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Autentica um usuário ativo pelo login e senha. */
    public boolean autenticar(String login, String senha) {
        if (login == null || login.isBlank() || senha == null || senha.isBlank()) {
            usuarioLogado = null;
            return false;
        }
        Usuario usuario = usuarioRepository.findByLoginIgnoreCaseAndAtivoTrue(login.trim()).orElse(null);
        if (usuario == null || usuario.isRedefinicaoPendente() || !validarSenha(usuario, senha)) {
            usuarioLogado = null;
            return false;
        }
        usuarioLogado = usuario;
        return true;
    }

    public void logout() { usuarioLogado = null; }
    public Usuario getUsuarioLogado() { return usuarioLogado; }
    public boolean isAdmin() { return usuarioLogado != null && PERFIL_ADMIN.equals(usuarioLogado.getPerfil()); }

    public Usuario exigirUsuarioLogado() {
        Usuario atual = usuarioLogado;
        if (atual == null) throw new IllegalStateException("Faça login antes de operar o PDV.");
        return exigirUsuarioAtivo(atual.getId());
    }

    /** Valida uma identidade fornecida pelo mecanismo de autenticação, sem usar a sessão global. */
    public Usuario exigirUsuarioAtivo(Long id) {
        if (id == null) throw new IllegalStateException("Sessão inválida. Faça login novamente.");
        return usuarioRepository.findById(id)
                .filter(u -> Boolean.TRUE.equals(u.getAtivo()) && !u.isRedefinicaoPendente())
                .orElseThrow(() -> new IllegalStateException("Sessão inválida. Faça login novamente."));
    }

    /** Confirma a senha de qualquer administrador ativo. */
    public boolean autorizarSupervisor(String senhaAdmin) {
        if (senhaAdmin == null || senhaAdmin.isBlank()) {
            return false;
        }
        List<Usuario> administradores = usuarioRepository.findByPerfilAndAtivoTrue(PERFIL_ADMIN);
        for (Usuario administrador : administradores) {
            if (!administrador.isRedefinicaoPendente() && validarSenha(administrador, senhaAdmin)) {
                return true;
            }
        }
        return false;
    }

    private boolean validarSenha(Usuario usuario, String senhaDigitada) {
        String senhaArmazenada = usuario.getSenha();
        if (senhaArmazenada == null) {
            return false;
        }
        if (senhaArmazenada.startsWith("$2a$") || senhaArmazenada.startsWith("$2b$")
                || senhaArmazenada.startsWith("$2y$")) {
            return passwordEncoder.matches(senhaDigitada, senhaArmazenada);
        }

        // Senhas legadas não são aceitas. V7 exige redefinição antes de autenticar.
        return false;
    }
}
