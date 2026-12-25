package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID; // Permite listar o extrato.
import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository; // Fornece persistência JPA.
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.nexo.system.domain.MovimentacaoCaixa; // Importa a entidade de movimentação.

/** Consultas JPA para o extrato de caixa. */
public interface MovimentacaoCaixaRepository extends JpaRepository<MovimentacaoCaixa, Long> { // Reúne operações do extrato.
    Optional<MovimentacaoCaixa> findByCaixaIdAndChaveOperacao(Long caixaId, UUID chaveOperacao);
    List<MovimentacaoCaixa> findByCaixaIdOrderByDataHoraAsc(Long caixaId); // Lista movimentações por caixa e horário.

    @Query("SELECT m.tipo, COUNT(m), COALESCE(SUM(m.valor), 0) FROM MovimentacaoCaixa m "
            + "WHERE m.dataHora >= :inicio AND m.dataHora < :fimExclusivo "
            + "AND (:operadorId IS NULL OR m.operadorId = :operadorId) "
            + "GROUP BY m.tipo ORDER BY m.tipo")
    List<Object[]> resumirPorPeriodo(@Param("inicio") LocalDateTime inicio,
                                     @Param("fimExclusivo") LocalDateTime fimExclusivo,
                                     @Param("operadorId") Long operadorId);
}
