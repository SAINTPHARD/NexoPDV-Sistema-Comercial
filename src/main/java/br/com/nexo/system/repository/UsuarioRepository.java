package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.nexo.system.domain.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByLoginIgnoreCaseAndAtivoTrue(String login);
    Optional<Usuario> findByLoginIgnoreCase(String login);
    List<Usuario> findByPerfilAndAtivoTrue(String perfil);
}
