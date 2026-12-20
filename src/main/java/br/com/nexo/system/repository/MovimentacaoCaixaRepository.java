package br.com.nexo.system.repository;

import java.util.List; // Permite listar o extrato.

import org.springframework.data.jpa.repository.JpaRepository; // Fornece persistência JPA.

import br.com.nexo.system.domain.MovimentacaoCaixa; // Importa a entidade de movimentação.

/** Consultas JPA para o extrato de caixa. */
public interface MovimentacaoCaixaRepository extends JpaRepository<MovimentacaoCaixa, Long> { // Reúne operações do extrato.
    List<MovimentacaoCaixa> findByCaixaIdOrderByDataHoraAsc(Long caixaId); // Lista movimentações por caixa e horário.
}
