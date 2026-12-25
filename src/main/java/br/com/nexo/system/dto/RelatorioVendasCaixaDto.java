package br.com.nexo.system.dto;

import br.com.nexo.system.service.RelatorioService.DashboardResumo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RelatorioVendasCaixaDto(LocalDate inicio, LocalDate fim, DashboardResumo vendas,
                                      long quantidadeMovimentacoes, BigDecimal totalSuprimentos,
                                      BigDecimal totalSangrias, List<Movimento> movimentacoes) {
    public RelatorioVendasCaixaDto {
        movimentacoes = List.copyOf(movimentacoes);
    }

    public record Movimento(String tipo, long quantidade, BigDecimal total) {}
}
