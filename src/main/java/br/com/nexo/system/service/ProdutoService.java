package br.com.nexo.system.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
        BigDecimal estoque = produto.getEstoqueAtual() == null ? BigDecimal.ZERO : produto.getEstoqueAtual();
        if (estoque.signum() < 0) {
            throw new IllegalArgumentException("O estoque atual não pode ser negativo.");
        }
        produto.setCodigoBarras(codigo);
        produto.setDescricao(descricao);
        produto.setPrecoVenda(produto.getPrecoVenda().setScale(2, RoundingMode.HALF_UP));
        produto.setEstoqueAtual(estoque.setScale(3, RoundingMode.HALF_UP));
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
        Produto produto = produtoRepository.findById(produtoId).orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        BigDecimal saldoAtual = produto.getEstoqueAtual() == null ? BigDecimal.ZERO : produto.getEstoqueAtual();
        produto.setEstoqueAtual(saldoAtual.add(quantidadeEntrada).setScale(3, RoundingMode.HALF_UP));
        return produtoRepository.save(produto);
    }
}
