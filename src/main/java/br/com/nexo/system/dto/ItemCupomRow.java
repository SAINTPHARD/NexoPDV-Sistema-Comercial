package br.com.nexo.system.dto;

import java.math.BigDecimal;
import java.util.Locale;

/** Representação imutável de uma linha de venda, independente do JavaFX. */
public record ItemCupomRow(int numero, Long produtoId, String codigo, String descricao,
        BigDecimal quantidade, BigDecimal unitario, BigDecimal subtotal) {
    public String qtdFormatada() {
        return String.format(Locale.of("pt", "BR"), "%.3f", quantidade);
    }
}
