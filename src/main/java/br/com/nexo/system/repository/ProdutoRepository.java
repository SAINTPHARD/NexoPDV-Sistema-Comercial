package br.com.nexo.system.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.nexo.system.domain.Produto;

/** Consultas CRUD e busca de produtos disponíveis para o PDV. */
public interface ProdutoRepository extends JpaRepository<Produto, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Produto p WHERE p.id = :id")
    Optional<Produto> bloquearPorId(@Param("id") Long id);

    // Pesquisa ativos e inativos por descrição ou código.
    List<Produto> findTop100ByDescricaoContainingIgnoreCaseOrCodigoBarrasContainingOrderByDescricaoAsc(String descricao, String codigoBarras);
    List<Produto> findTop100ByAtivoFalseAndDescricaoContainingIgnoreCaseOrAtivoFalseAndCodigoBarrasContainingOrderByDescricaoAsc(String descricao, String codigoBarras);
    List<Produto> findTop100ByOrderByDescricaoAsc();
    List<Produto> findTop100ByAtivoFalseOrderByDescricaoAsc();

    // Confere se outro registro já usa o código informado.
    boolean existsByCodigoBarrasAndIdNot(String codigoBarras, Long id);

    // Confere duplicidade ao cadastrar um produto novo.
    boolean existsByCodigoBarras(String codigoBarras);

    // Spring Data filtra por descrição ou código sem diferenciar maiúsculas.
    List<Produto> findTop50ByAtivoTrueAndDescricaoContainingIgnoreCaseOrAtivoTrueAndCodigoBarrasContainingOrderByDescricaoAsc(String descricao, String codigoBarras);

    // Spring Data lista os primeiros produtos ativos em ordem alfabética.
    List<Produto> findTop50ByAtivoTrueOrderByDescricaoAsc();

    // Spring Data localiza um produto ativo pelo código exato.
    Optional<Produto> findByCodigoBarrasAndAtivoTrue(String codigoBarras);
    Optional<Produto> findByCodigoBarras(String codigoBarras);
}
