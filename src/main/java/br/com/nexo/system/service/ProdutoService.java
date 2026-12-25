package br.com.nexo.system.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.repository.ProdutoRepository;

@Service
public class ProdutoService {
    private final ProdutoRepository produtoRepository;

    public ProdutoService(ProdutoRepository produtoRepository) {
        this.produtoRepository = produtoRepository;
    }

    @Transactional
    public Produto salvarOuAtualizar(Produto produto) {
        if (produto == null) {
            throw new IllegalArgumentException("Informe os dados do produto.");
        }
        String descricao = produto.getDescricao() == null ? "" : produto.getDescricao().trim();
        if (descricao.isBlank()) {
            throw new IllegalArgumentException("A descrição do produto é obrigatória.");
        }
        if (descricao.length() > 150) {
            throw new IllegalArgumentException("A descrição deve ter até 150 caracteres.");
        }
        if (produto.getPrecoVenda() == null || produto.getPrecoVenda().signum() <= 0) {
            throw new IllegalArgumentException("O preço de venda deve ser maior que zero.");
        }
        String codigo = produto.getCodigoBarras() == null ? null : produto.getCodigoBarras().trim();
        codigo = codigo == null || codigo.isBlank() ? null : codigo;
        if (codigo != null && produto.getId() == null && produtoRepository.existsByCodigoBarras(codigo)) {
            throw new IllegalArgumentException("Já existe um produto com este código de barras.");
        }
        if (codigo != null && produto.getId() != null && produtoRepository.existsByCodigoBarrasAndIdNot(codigo, produto.getId())) {
            throw new IllegalArgumentException("Já existe outro produto com este código de barras.");
        }
        if (codigo != null && codigo.length() > 50) throw new IllegalArgumentException("Código de barras deve ter até 50 caracteres.");
        if (produto.getId() != null) {
            // A edição usa o mesmo bloqueio que vendas e reposições.
            produtoRepository.bloquearPorId(produto.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        }
        BigDecimal estoque = produto.getEstoqueAtual() == null ? BigDecimal.ZERO : produto.getEstoqueAtual();
        if (estoque.signum() < 0) {
            throw new IllegalArgumentException("O estoque atual não pode ser negativo.");
        }
        produto.setCodigoBarras(codigo);
        produto.setDescricao(descricao);
        BigDecimal preco = produto.getPrecoVenda().setScale(2, RoundingMode.HALF_UP);
        BigDecimal saldo = estoque.setScale(3, RoundingMode.HALF_UP);
        if (preco.signum() <= 0 || preco.precision() > 10 || saldo.precision() > 10) {
            throw new IllegalArgumentException("Preço ou estoque fora dos limites permitidos.");
        }
        produto.setPrecoVenda(preco);
        produto.setEstoqueAtual(saldo);
        return produtoRepository.save(produto);
    }

    @Transactional
    public Produto reporEstoque(Long produtoId, BigDecimal quantidadeEntrada) {
        if (produtoId == null) {
            throw new IllegalArgumentException("Selecione um produto para repor o estoque.");
        }
        if (quantidadeEntrada == null || quantidadeEntrada.signum() <= 0) {
            throw new IllegalArgumentException("A quantidade de entrada deve ser maior que zero.");
        }
        Produto produto = produtoRepository.bloquearPorId(produtoId).orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        BigDecimal saldoAtual = produto.getEstoqueAtual() == null ? BigDecimal.ZERO : produto.getEstoqueAtual();
        BigDecimal reposicao = quantidadeEntrada.setScale(3, RoundingMode.HALF_UP);
        BigDecimal novoSaldo = saldoAtual.add(reposicao).setScale(3, RoundingMode.HALF_UP);
        if (reposicao.signum() <= 0 || novoSaldo.precision() > 10) throw new IllegalArgumentException("Quantidade fora dos limites permitidos.");
        produto.setEstoqueAtual(novoSaldo);
        return produtoRepository.save(produto);
    }

    @Transactional
    public Produto alterarStatus(Long produtoId, Boolean ativo) {
        if (produtoId == null) {
            throw new IllegalArgumentException("Selecione um produto para alterar o status.");
        }
        if (ativo == null) {
            throw new IllegalArgumentException("Informe se o produto deve ficar ativo.");
        }
        Produto produto = produtoRepository.bloquearPorId(produtoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Produto n\u00e3o encontrado."));
        produto.setAtivo(ativo);
        return produtoRepository.save(produto);
    }
}
