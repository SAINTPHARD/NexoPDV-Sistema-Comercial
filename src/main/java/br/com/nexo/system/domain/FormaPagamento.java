package br.com.nexo.system.domain;

import java.util.Locale;

/** Mantém os rótulos existentes no banco e valida as modalidades suportadas. */
public enum FormaPagamento {
    DINHEIRO("DINHEIRO"), PIX("PIX"),
    DEBITO("CARTÃO DE DÉBITO"), CREDITO("CARTÃO DE CRÉDITO");

    private final String descricao;
    FormaPagamento(String descricao) { this.descricao = descricao; }
    public String descricao() { return descricao; }

    public static FormaPagamento de(String valor) {
        if (valor == null) throw new IllegalArgumentException("Selecione a forma de pagamento.");
        return switch (valor.trim().toUpperCase(Locale.ROOT)) {
            case "DINHEIRO" -> DINHEIRO;
            case "PIX", "P.I.X" -> PIX;
            case "DEBITO", "DÉBITO", "CARTAO DE DEBITO", "CARTÃO DE DÉBITO" -> DEBITO;
            case "CREDITO", "CRÉDITO", "CARTAO DE CREDITO", "CARTÃO DE CRÉDITO" -> CREDITO;
            default -> throw new IllegalArgumentException("Forma de pagamento inválida.");
        };
    }
}
