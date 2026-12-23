package br.com.nexo.system.web;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Autenticação por sessão HTTP, independente do usuário global do desktop. */
@Service
@Profile("web")
public class WebUsuarioDetailsService implements UserDetailsService {
    private static final Set<String> PERFIS = Set.of("ADMIN", "OPERADOR");
    private final UsuarioRepository usuarios;

    public WebUsuarioDetailsService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    public Usuario contaAtiva(String login) {
        if (login == null || login.isBlank() || login.length() > 50) {
            throw new UsernameNotFoundException("Credenciais inválidas");
        }
        return usuarios.findByLoginIgnoreCaseAndAtivoTrue(login.strip())
                .filter(u -> Boolean.TRUE.equals(u.getAtivo()) && !u.isRedefinicaoPendente())
                .filter(u -> u.getPerfil() != null && PERFIS.contains(u.getPerfil()))
                .filter(u -> u.getSenha() != null && u.getSenha().matches("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}"))
                .orElseThrow(() -> new UsernameNotFoundException("Credenciais inválidas"));
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        Usuario u = contaAtiva(login);
        return User.withUsername(u.getLogin()).password(u.getSenha()).roles(u.getPerfil()).build();
    }
}
