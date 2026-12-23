package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID; // Permite listar o extrato.

import org.springframework.data.jpa.repository.JpaRepository; // Fornece persistência JPA.

import br.com.nexo.system.domain.MovimentacaoCaixa; // Importa a entidade de movimentação.

/** Consultas JPA para o extrato de caixa. */
public interface MovimentacaoCaixaRepository extends JpaRepository<MovimentacaoCaixa, Long> { // Reúne operações do extrato.
    Optional<MovimentacaoCaixa> findByCaixaIdAndChaveOperacao(Long caixaId, UUID chaveOperacao);
    List<MovimentacaoCaixa> findByCaixaIdOrderByDataHoraAsc(Long caixaId); // Lista movimentações por caixa e horário.
}
