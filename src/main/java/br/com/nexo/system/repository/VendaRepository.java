package br.com.nexo.system.repository;

import java.math.BigDecimal; // Representa somas monetárias exatas.
import java.time.LocalDateTime; // Define o início do período de vendas.
import java.util.List; // Representa as vendas carregadas.
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable; // Limita a janela do histórico.
import org.springframework.data.jpa.repository.JpaRepository; // Fornece operações JPA.
import org.springframework.data.jpa.repository.Query; // Permite somar vendas por consulta JPQL.
import org.springframework.data.repository.query.Param; // Vincula o horário de início.

import br.com.nexo.system.domain.Venda; // Importa a entidade de venda.

/** Repositório Spring Data para operações CRUD e totais de venda. */
public interface VendaRepository extends JpaRepository<Venda, Long> { // Reúne consultas de vendas.
    @Query("SELECT COALESCE(SUM(v.valorTotal), 0) FROM Venda v WHERE v.status = 'CONCLUIDA' AND v.dataHora BETWEEN :inicio AND :fim")
    BigDecimal somarFaturamento(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);
    @Query("SELECT COUNT(v) FROM Venda v WHERE v.status = 'CONCLUIDA' AND v.dataHora BETWEEN :inicio AND :fim")
    long contarVendasConcluidas(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

    @Query("SELECT v.formaPagamento, COUNT(v), COALESCE(SUM(v.valorTotal), 0) "
            + "FROM Venda v WHERE v.dataHora BETWEEN :inicio AND :fim AND v.status = 'CONCLUIDA' "
            + "GROUP BY v.formaPagamento ORDER BY SUM(v.valorTotal) DESC")
    List<Object[]> resumirPorFormaPagamento(@Param("inicio") LocalDateTime inicio,
                                            @Param("fim") LocalDateTime fim);

    @Query("SELECT i.produto.codigoBarras, i.produto.descricao, COALESCE(SUM(i.quantidade), 0), "
            + "COALESCE(SUM(i.subtotal), 0) FROM ItemVenda i "
            + "WHERE i.venda.dataHora BETWEEN :inicio AND :fim AND i.venda.status = 'CONCLUIDA' AND i.cancelado = false "
            + "GROUP BY i.produto.codigoBarras, i.produto.descricao ORDER BY SUM(i.subtotal) DESC")
    List<Object[]> rankingProdutos(@Param("inicio") LocalDateTime inicio,
                                   @Param("fim") LocalDateTime fim, Pageable pageable);

    @Query("SELECT DISTINCT v FROM Venda v LEFT JOIN FETCH v.itens WHERE v.chaveFinalizacao = :chave AND v.operadorId = :operador ORDER BY v.id")
    Optional<Venda> buscarConfirmacaoWeb(@Param("chave") UUID chave, @Param("operador") Long operador);

    // JpaRepository fornece save, consultas por ID e paginação sem implementação manual.
    @Query("SELECT COALESCE(SUM(v.valorTotal), 0) FROM Venda v "
            + "WHERE v.caixaId = :caixaId AND v.status = 'CONCLUIDA' AND v.formaPagamento = 'DINHEIRO'")
    BigDecimal somarVendasEmDinheiroDoCaixa(@Param("caixaId") Long caixaId);

    @Query("SELECT v.formaPagamento, COUNT(v), COALESCE(SUM(v.valorTotal), 0) "
            + "FROM Venda v WHERE v.caixaId = :caixaId AND v.status = 'CONCLUIDA' GROUP BY v.formaPagamento ORDER BY v.formaPagamento")
    List<Object[]> resumirPagamentosDoCaixa(@Param("caixaId") Long caixaId);

    @Query("SELECT COUNT(v) FROM Venda v WHERE v.caixaId = :caixaId AND v.status = 'CONCLUIDA'")
    int contarVendasDoCaixa(@Param("caixaId") Long caixaId);

    @Query("SELECT v.id FROM Venda v ORDER BY v.dataHora DESC, v.id DESC")
    List<Long> findIdsUltimasVendas(Pageable pageable);

    @Query("SELECT DISTINCT v FROM Venda v LEFT JOIN FETCH v.itens i LEFT JOIN FETCH i.produto "
            + "WHERE v.id IN :ids ORDER BY v.dataHora DESC, v.id DESC")
    List<Venda> findVendasComItens(@Param("ids") List<Long> ids);
}
