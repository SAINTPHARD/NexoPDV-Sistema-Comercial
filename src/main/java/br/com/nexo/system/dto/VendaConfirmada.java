package br.com.nexo.system.dto;

import br.com.nexo.system.domain.Venda;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Comparator;
import br.com.nexo.system.domain.ItemVenda;
import java.util.UUID;

/** Resposta imutável baseada nos dados persistidos, sem entidades JPA nem credenciais. */
public record VendaConfirmada(Long id, UUID chave, Long versao, Long caixaId, Long operadorId,
        String operadorNome, LocalDateTime dataHora, String status, String formaPagamento,
        BigDecimal valorTotal, BigDecimal valorPago, BigDecimal troco, List<ItemConfirmado> itens) {

    public static VendaConfirmada de(Venda v) {
        var itens = v.getItens().stream().sorted(Comparator.comparing(ItemVenda::getId)).map(i -> new ItemConfirmado(i.getId(), i.getCodigoBarrasSnapshot(),
                i.getDescricaoSnapshot(), i.getQuantidade(), i.getPrecoUnitario(), i.getSubtotal())).toList();
        return new VendaConfirmada(v.getId(), v.getChaveFinalizacao(), v.getVersaoCarrinho(),
                v.getCaixaId(), v.getOperadorId(), v.getOperadorNome(), v.getDataHora(), v.getStatus(),
                v.getFormaPagamento(), v.getValorTotal(), v.getValorPago(), v.getTroco(), itens);
    }

    public record ItemConfirmado(Long id, String codigo, String descricao, BigDecimal quantidade,
                                BigDecimal unitario, BigDecimal subtotal) {}
}
