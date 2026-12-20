package br.com.nexo.system.ui;

import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import org.junit.jupiter.api.Test;

class EntradaNumericaTest {
    @Test
    void aceitaFormatoBrasileiroSemArredondarEntradasInvalidas() {
        assertEquals(new BigDecimal("1234.56"), EntradaNumerica.lerValor("R$ 1.234,56"));
        assertEquals(new BigDecimal("0.125"), EntradaNumerica.lerQuantidade("0,125"));
        assertNull(EntradaNumerica.lerValor("10,005"));
        assertNull(EntradaNumerica.lerQuantidade("1e9"));
    }
}
