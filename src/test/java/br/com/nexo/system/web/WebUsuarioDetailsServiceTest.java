package br.com.nexo.system.web;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebUsuarioDetailsServiceTest {
    private final UsuarioRepository repository = mock(UsuarioRepository.class);
    private final WebUsuarioDetailsService service = new WebUsuarioDetailsService(repository);

    private Usuario usuario(String perfil) {
        Usuario u = new Usuario();
        u.setLogin("caixa");
        u.setPerfil(perfil);
        u.setAtivo(true);
        u.definirSenha("senha-de-teste-local", new BCryptPasswordEncoder(4));
        return u;
    }

    @Test void autenticaContaAtivaComPerfil() {
        Usuario u = usuario("OPERADOR");
        when(repository.findByLoginIgnoreCaseAndAtivoTrue("caixa")).thenReturn(Optional.of(u));
        var result = service.loadUserByUsername("caixa");
        assertEquals("caixa", result.getUsername());
        assertEquals("ROLE_OPERADOR", result.getAuthorities().iterator().next().getAuthority());
    }

    @Test void recusaContaPendente() {
        Usuario u = usuario("ADMIN");
        u.exigirRedefinicao();
        when(repository.findByLoginIgnoreCaseAndAtivoTrue("caixa")).thenReturn(Optional.of(u));
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("caixa"));
    }

    @Test void recusaContaComPerfilDesconhecido() {
        when(repository.findByLoginIgnoreCaseAndAtivoTrue("caixa"))
                .thenReturn(Optional.of(usuario("DESCONHECIDO")));
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("caixa"));
    }

    @Test void recusaContaInexistente() {
        when(repository.findByLoginIgnoreCaseAndAtivoTrue("caixa")).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("caixa"));
    }
}
