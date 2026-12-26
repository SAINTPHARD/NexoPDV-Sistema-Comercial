package br.com.nexo.system.service;

import br.com.nexo.system.dto.RelatorioVendasCaixaDto;
import br.com.nexo.system.dto.RelatorioVendasCaixaDto.Movimento;
import br.com.nexo.system.repository.MovimentacaoCaixaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Combina os agregados de venda já usados pelo desktop com os agregados persistidos do caixa. */
@Service
@Transactional(readOnly = true)
public class RelatorioWebService {
    private final RelatorioService relatorios;
    private final MovimentacaoCaixaRepository movimentacoes;

    public RelatorioWebService(RelatorioService relatorios, MovimentacaoCaixaRepository movimentacoes) {
        this.relatorios = relatorios;
        this.movimentacoes = movimentacoes;
    }

    public RelatorioVendasCaixaDto gerar(LocalDate inicio, LocalDate fim, Long operadorId) {
        var vendas = relatorios.gerarDashboardWeb(inicio, fim, operadorId);
        var saoPaulo = ZoneId.of("America/Sao_Paulo");
        var inicioPeriodo = inicio.atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var fimPeriodoExclusivo = fim.plusDays(1).atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        List<Movimento> resumoMovimentos = movimentacoes.resumirPorPeriodo(inicioPeriodo, fimPeriodoExclusivo,
                        operadorId).stream()
                .map(row -> new Movimento(String.valueOf(row[0]), ((Number) row[1]).longValue(), decimal(row[2])))
                .toList();
        long quantidade = resumoMovimentos.stream().mapToLong(Movimento::quantidade).sum();
        BigDecimal suprimentos = totalDoTipo(resumoMovimentos, "SUPRIMENTO");
        BigDecimal sangrias = totalDoTipo(resumoMovimentos, "SANGRIA");
        return new RelatorioVendasCaixaDto(inicio, fim, vendas, quantidade, suprimentos, sangrias,
                resumoMovimentos);
    }

    private static BigDecimal totalDoTipo(List<Movimento> resumo, String tipo) {
        return resumo.stream().filter(movimento -> tipo.equals(movimento.tipo()))
                .map(Movimento::total).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    private static BigDecimal decimal(Object valor) {
        if (valor instanceof BigDecimal decimal) return decimal.setScale(2);
        if (valor instanceof Number numero) return new BigDecimal(numero.toString()).setScale(2);
        return BigDecimal.ZERO.setScale(2);
    }
}
