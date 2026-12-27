package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import br.com.nexo.system.domain.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByLoginIgnoreCaseAndAtivoTrue(String login);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Usuario> findByLoginIgnoreCase(String login);
    boolean existsByLoginIgnoreCaseAndRedefinicaoPendenteTrue(String login);
    List<Usuario> findByPerfilAndAtivoTrue(String perfil);
    List<Usuario> findAllByOrderByNomeAsc();
    boolean existsByLoginIgnoreCase(String login);
    boolean existsByPerfilIgnoreCase(String perfil);
    long countByPerfilIgnoreCaseAndAtivoTrue(String perfil);
}
