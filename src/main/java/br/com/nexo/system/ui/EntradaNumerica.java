package br.com.nexo.system.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Parser compartilhado para os campos monetários e de quantidade da interface. */
final class EntradaNumerica {
    private EntradaNumerica() { }

    static BigDecimal lerValor(String texto) { return ler(texto, 2); }
    static BigDecimal lerQuantidade(String texto) { return ler(texto, 3); }
    private static BigDecimal ler(String texto, int escala) {
        if (texto == null || texto.isBlank()) return null;
        String normalizado = texto.trim().replace("R$", "").replaceAll("\\s", "");
        if (normalizado.contains(",")) normalizado = normalizado.replace(".", "").replace(',', '.');
        // Não aceita expoentes, símbolos ou excesso de casas decimais.
        if (!normalizado.matches("-?\\d+(\\.\\d+)?")) return null;
        try {
            return new BigDecimal(normalizado).setScale(escala, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException erro) {
            return null;
        }
    }
}
