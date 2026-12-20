package br.com.nexo.system.repository;

import java.util.Optional; // Permite caixa aberto ausente.

import org.springframework.data.jpa.repository.JpaRepository; // Fornece persistência JPA.

import br.com.nexo.system.domain.Caixa; // Importa a entidade de caixa.

/** Consultas JPA para turnos de caixa. */
public interface CaixaRepository extends JpaRepository<Caixa, Long> { // Reúne operações de caixa.
    Optional<Caixa> findFirstByStatusOrderByDataAberturaDesc(String status); // Localiza o turno mais recente pelo status.
}
