package br.com.nexo.system.dto;

import br.com.nexo.system.domain.ItemVenda;
import br.com.nexo.system.domain.Venda;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Visão de histórico sem documento do cliente ou identidade do operador. */
public record VendaHistoricoDto(Long id, LocalDateTime dataHora, String status, String formaPagamento,
                                BigDecimal valorTotal, BigDecimal valorPago, BigDecimal troco,
                                String cancelamentoMotivo, LocalDateTime canceladaEm, Long canceladaPorId,
                                List<Item> itens) {
    public VendaHistoricoDto {
        itens = List.copyOf(itens);
    }

    public static VendaHistoricoDto de(Venda venda) {
        List<Item> itens = venda.getItens().stream().map(VendaHistoricoDto::item).toList();
        return new VendaHistoricoDto(venda.getId(), venda.getDataHora(), venda.getStatus(),
                venda.getFormaPagamento(), venda.getValorTotal(), venda.getValorPago(), venda.getTroco(),
                venda.getCancelamentoMotivo(), venda.getCanceladaEm(), venda.getCanceladaPorId(), itens);
    }

    private static Item item(ItemVenda item) {
        String codigo = item.getCodigoBarrasSnapshot();
        String descricao = item.getDescricaoSnapshot();
        if (item.getProduto() != null) {
            if (codigo == null) codigo = item.getProduto().getCodigoBarras();
            if (descricao == null) descricao = item.getProduto().getDescricao();
        }
        return new Item(item.getId(), codigo, descricao, item.getQuantidade(), item.getPrecoUnitario(), item.getSubtotal());
    }

    public record Item(Long id, String codigo, String descricao, BigDecimal quantidade,
                       BigDecimal precoUnitario, BigDecimal subtotal) {}
}
