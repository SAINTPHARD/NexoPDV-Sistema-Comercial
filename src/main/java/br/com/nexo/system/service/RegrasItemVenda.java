package br.com.nexo.system.service;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.dto.ItemCupomRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** Regras de composição e cálculo de itens compartilhadas entre JavaFX e web. */
public final class RegrasItemVenda {
    private RegrasItemVenda() {}

    public record EntradaCodigo(String codigo, BigDecimal quantidade) {}

    public static EntradaCodigo interpretarCodigo(String entrada) {
        if (entrada == null || entrada.isBlank() || entrada.length() > 150) {
            throw new IllegalArgumentException("Informe um código de barras válido.");
        }
        String[] partes = entrada.strip().split("\\*", 2);
        String codigo = partes[partes.length - 1].strip();
        if (codigo.isBlank() || codigo.length() > 50 || codigo.contains("*")) {
            throw new IllegalArgumentException("Informe um código de barras válido.");
        }
        BigDecimal quantidade = partes.length == 1 ? BigDecimal.ONE : interpretarQuantidade(partes[0]);
        return new EntradaCodigo(codigo, quantidade);
    }

    public static BigDecimal interpretarQuantidade(String texto) {
        if (texto == null || !texto.strip().matches("[0-9]{1,10}([.,][0-9]{1,3})?")) {
            throw new IllegalArgumentException("Informe uma quantidade com até três casas decimais.");
        }
        return validarQuantidade(new BigDecimal(texto.strip().replace(',', '.')));
    }

    public static BigDecimal valorExato(BigDecimal valor, int escala, int precisao, String campo) {
        if (valor == null) throw new IllegalArgumentException(campo + " obrigatório.");
        try {
            BigDecimal normalizado = valor.setScale(escala, RoundingMode.UNNECESSARY);
            if (normalizado.precision() > precisao) throw new ArithmeticException();
            return normalizado;
        } catch (ArithmeticException erro) {
            throw new IllegalArgumentException(campo + " excede a precisão permitida.");
        }
    }

    public static BigDecimal validarQuantidade(BigDecimal quantidade) {
        BigDecimal valor = valorExato(quantidade, 3, 10, "Quantidade");
        if (valor.signum() <= 0) throw new IllegalArgumentException("A quantidade deve ser maior que zero.");
        return valor;
    }

    public static BigDecimal validarPreco(BigDecimal preco) {
        BigDecimal valor = valorExato(preco, 2, 10, "Preço do produto");
        if (valor.signum() <= 0) throw new IllegalArgumentException("Preço inválido.");
        return valor;
    }

    public static BigDecimal subtotal(BigDecimal preco, BigDecimal quantidade) {
        return valorExato(preco.multiply(quantidade).setScale(2, RoundingMode.HALF_UP), 2, 10, "Subtotal");
    }

    public static BigDecimal total(List<ItemCupomRow> linhas) {
        return valorExato(linhas.stream().map(ItemCupomRow::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add), 2, 10, "Total da venda");
    }

    public static ItemCupomRow criarLinha(int numero, Produto produto, BigDecimal quantidade,
                                         List<ItemCupomRow> linhas) {
        Objects.requireNonNull(linhas, "Itens obrigatórios.");
        if (produto == null || produto.getId() == null) throw new IllegalArgumentException("Produto inválido.");
        if (!Boolean.TRUE.equals(produto.getAtivo())) throw new IllegalStateException("Produto inativo: " + produto.getDescricao());
        BigDecimal qtd = validarQuantidade(quantidade);
        BigDecimal acumulado = linhas.stream()
                .filter(item -> Objects.equals(item.produtoId(), produto.getId()))
                .map(ItemCupomRow::quantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal disponivel = produto.getEstoqueAtual() == null ? BigDecimal.ZERO : produto.getEstoqueAtual();
        if (acumulado.add(qtd).compareTo(disponivel) > 0) {
            throw new IllegalStateException("Estoque insuficiente para: " + produto.getDescricao()
                    + ". Disponível: " + disponivel.toPlainString());
        }
        BigDecimal preco = validarPreco(produto.getPrecoVenda());
        BigDecimal subtotal = subtotal(preco, qtd);
        valorExato(total(linhas).add(subtotal), 2, 10, "Total da venda");
        return new ItemCupomRow(numero, produto.getId(), produto.getCodigoBarras(), produto.getDescricao(),
                qtd, preco, subtotal);
    }
}
