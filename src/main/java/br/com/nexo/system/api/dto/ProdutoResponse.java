package br.com.nexo.system.api.dto;

import java.math.BigDecimal;

import br.com.nexo.system.domain.Produto;

public record ProdutoResponse(
        Long id,
        String codigoBarras,
        String descricao,
        BigDecimal precoVenda,
        BigDecimal estoqueAtual
) {
    public static ProdutoResponse fromEntity(Produto produto) {
        return new ProdutoResponse(produto.getId(), produto.getCodigoBarras(), produto.getDescricao(),
                produto.getPrecoVenda(), produto.getEstoqueAtual());
    }
}
