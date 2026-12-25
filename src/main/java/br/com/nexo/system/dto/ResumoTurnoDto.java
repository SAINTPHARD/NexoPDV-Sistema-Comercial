package br.com.nexo.system.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Totais de vendas e de dinheiro físico são intencionalmente separados. */
public record ResumoTurnoDto(Long caixaId, String status, LocalDateTime dataAbertura, LocalDateTime dataFechamento,
        Long operadorAberturaId, Long operadorFechamentoId, BigDecimal fundoInicial, BigDecimal vendasDinheiro,
        BigDecimal totalVendas, int quantidadeVendas, List<TotalPagamento> pagamentos,
        BigDecimal totalSuprimentos, BigDecimal totalSangrias, BigDecimal saldoPrevisto,
        BigDecimal valorContado, BigDecimal diferenca, List<MovimentoCaixaDto> movimentacoes,
        String versao, UUID chaveFechamento) {
    public record TotalPagamento(String forma, long quantidade, BigDecimal total) {}
}
