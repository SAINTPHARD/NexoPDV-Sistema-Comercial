package br.com.nexo.system.repository;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param; // Permite caixa aberto ausente.

import org.springframework.data.jpa.repository.JpaRepository; // Fornece persistência JPA.

import br.com.nexo.system.domain.Caixa; // Importa a entidade de caixa.

/** Consultas JPA para turnos de caixa. */
public interface CaixaRepository extends JpaRepository<Caixa, Long> { // Reúne operações de caixa.
    Optional<Caixa> findByChaveAbertura(UUID chaveAbertura);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Caixa c WHERE c.status = 'ABERTO'")
    Optional<Caixa> bloquearCaixaAberto();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Caixa c WHERE c.id = :id")
    Optional<Caixa> bloquearPorId(@Param("id") Long id);

    Optional<Caixa> findFirstByStatusOrderByDataAberturaDesc(String status); // Localiza o turno mais recente pelo status.
}
