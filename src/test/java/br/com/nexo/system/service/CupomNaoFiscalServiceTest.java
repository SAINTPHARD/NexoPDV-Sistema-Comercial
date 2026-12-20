package br.com.nexo.system.service;

import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.ui.PdvController.ItemCupomRow;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CupomNaoFiscalServiceTest {
    @Test
    void geraComprovanteDeProdutoComCodigoCurto() {
        var service = new CupomNaoFiscalService();
        var venda = new Venda();
        venda.setValorTotal(new BigDecimal("14.90"));
        venda.setValorPago(new BigDecimal("20.00"));
        venda.setTroco(new BigDecimal("5.10"));
        venda.setFormaPagamento("DINHEIRO");
        var item = new ItemCupomRow(1, 1L, "00001", "PAO FRANCES",
                BigDecimal.ONE, new BigDecimal("14.90"), new BigDecimal("14.90"));
        String cupom = service.gerarTextoCupom(venda, List.of(item), "Operador teste");
        assertTrue(cupom.contains("000001"));
        assertTrue(cupom.contains("14,90"));
        assertTrue(cupom.contains("SEM VALIDADE FISCAL"));
    }
}
