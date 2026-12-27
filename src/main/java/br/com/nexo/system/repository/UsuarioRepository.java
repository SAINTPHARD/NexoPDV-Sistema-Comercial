package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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
    long countBySolicitacaoPendenteTrue();
    @Query(value = "SELECT EXISTS (SELECT 1 FROM public.vendas WHERE operador_id = :id) OR EXISTS (SELECT 1 FROM public.movimentacoes_caixa WHERE operador_id = :id)", nativeQuery = true)
    boolean possuiMovimentacoes(@Param("id") Long id);
}
