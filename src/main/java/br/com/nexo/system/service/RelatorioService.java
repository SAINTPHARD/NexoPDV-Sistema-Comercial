package br.com.nexo.system.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexo.system.repository.VendaRepository;

/** Consolida indicadores de venda e exporta relatórios gerenciais. */
@Service
@Transactional(readOnly = true)
public class RelatorioService {
    private static final DateTimeFormatter NOME_ARQUIVO = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final VendaRepository vendaRepository;

    public RelatorioService(VendaRepository vendaRepository) {
        this.vendaRepository = vendaRepository;
    }

    public record ResumoPagamentoRow(String formaPagamento, long quantidadeVendas, BigDecimal total) { }
    public record RankingProdutoRow(String codigoBarras, String descricao,
                                    BigDecimal quantidadeVendida, BigDecimal faturamento) { }
    public record DashboardResumo(BigDecimal faturamentoTotal, long totalVendas, BigDecimal ticketMedio,
                                  List<ResumoPagamentoRow> porPagamento,
                                  List<RankingProdutoRow> topProdutos) {
        public DashboardResumo {
            porPagamento = List.copyOf(porPagamento);
            topProdutos = List.copyOf(topProdutos);
        }
    }

    /** Monta os indicadores de vendas para o intervalo inclusivo informado. */
    public DashboardResumo gerarDashboard(LocalDate inicio, LocalDate fim) {
        return gerarDashboard(inicio, fim, null);
    }

    public DashboardResumo gerarDashboard(LocalDate inicio, LocalDate fim, Long operadorId) {
        if (inicio == null || fim == null || fim.isBefore(inicio)) {
            throw new IllegalArgumentException("Informe um intervalo de datas válido.");
        }
        if (LocalDate.MAX.equals(fim)) {
            throw new IllegalArgumentException("A data final está fora do intervalo permitido.");
        }
        LocalDateTime inicioPeriodo = inicio.atStartOfDay();
        LocalDateTime fimPeriodoExclusivo = fim.plusDays(1).atStartOfDay();
        BigDecimal faturamento = vendaRepository.somarFaturamento(inicioPeriodo, fimPeriodoExclusivo, operadorId);
        long totalVendas = vendaRepository.contarVendasConcluidas(inicioPeriodo, fimPeriodoExclusivo, operadorId);
        BigDecimal ticketMedio = totalVendas == 0 ? BigDecimal.ZERO.setScale(2)
                : faturamento.divide(BigDecimal.valueOf(totalVendas), 2, RoundingMode.HALF_UP);

        List<ResumoPagamentoRow> pagamentos = vendaRepository
                .resumirPorFormaPagamento(inicioPeriodo, fimPeriodoExclusivo, operadorId).stream()
                .map(row -> new ResumoPagamentoRow((String) row[0], ((Number) row[1]).longValue(), decimal(row[2])))
                .toList();
        List<RankingProdutoRow> produtos = vendaRepository
                .rankingProdutos(inicioPeriodo, fimPeriodoExclusivo, operadorId, PageRequest.of(0, 10)).stream()
                .map(row -> new RankingProdutoRow((String) row[0], (String) row[1], decimal(row[2]), decimal(row[3])))
                .toList();
        return new DashboardResumo(faturamento, totalVendas, ticketMedio, pagamentos, produtos);
    }

    /** Usa dias civis de SÃ£o Paulo e limites UTC para as consultas do perfil web. */
    public DashboardResumo gerarDashboardWeb(LocalDate inicio, LocalDate fim, Long operadorId) {
        if (inicio == null || fim == null || fim.isBefore(inicio) || LocalDate.MAX.equals(fim)) {
            throw new IllegalArgumentException("Informe um intervalo de datas vÃ¡lido.");
        }
        ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
        LocalDateTime inicioUtc = inicio.atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime fimUtc = fim.plusDays(1).atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        BigDecimal faturamento = vendaRepository.somarFaturamento(inicioUtc, fimUtc, operadorId);
        long totalVendas = vendaRepository.contarVendasConcluidas(inicioUtc, fimUtc, operadorId);
        BigDecimal ticketMedio = totalVendas == 0 ? BigDecimal.ZERO.setScale(2)
                : faturamento.divide(BigDecimal.valueOf(totalVendas), 2, RoundingMode.HALF_UP);
        List<ResumoPagamentoRow> pagamentos = vendaRepository.resumirPorFormaPagamento(inicioUtc, fimUtc, operadorId).stream()
                .map(row -> new ResumoPagamentoRow((String) row[0], ((Number) row[1]).longValue(), decimal(row[2])))
                .toList();
        List<RankingProdutoRow> produtos = vendaRepository.rankingProdutos(inicioUtc, fimUtc, operadorId, PageRequest.of(0, 10)).stream()
                .map(row -> new RankingProdutoRow((String) row[0], (String) row[1], decimal(row[2]), decimal(row[3])))
                .toList();
        return new DashboardResumo(faturamento, totalVendas, ticketMedio, pagamentos, produtos);
    }

    /** Salva os indicadores e listas em um arquivo TXT UTF-8. */
    public Path exportarRelatorioTxt(LocalDate inicio, LocalDate fim, DashboardResumo resumo) throws IOException {
        Path pasta = Path.of("relatorios");
        Files.createDirectories(pasta);
        Path arquivo = pasta.resolve("relatorio_vendas_" + LocalDateTime.now().format(NOME_ARQUIVO) + ".txt");
        Files.writeString(arquivo, montarRelatorio(inicio, fim, resumo), StandardCharsets.UTF_8);
        return arquivo.toAbsolutePath();
    }

    private String montarRelatorio(LocalDate inicio, LocalDate fim, DashboardResumo resumo) {
        NumberFormat moeda = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
        NumberFormat quantidade = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
        quantidade.setMaximumFractionDigits(3);
        StringBuilder texto = new StringBuilder("NEXO PDV - RELATÓRIO DE VENDAS\n")
                .append("Período: ").append(DATA.format(inicio)).append(" a ").append(DATA.format(fim)).append("\n\n")
                .append("RESUMO\n")
                .append("Faturamento total: ").append(moeda.format(resumo.faturamentoTotal())).append('\n')
                .append("Vendas concluídas: ").append(resumo.totalVendas()).append('\n')
                .append("Ticket médio: ").append(moeda.format(resumo.ticketMedio())).append("\n\n")
                .append("FATURAMENTO POR FORMA DE PAGAMENTO\n");
        for (ResumoPagamentoRow row : resumo.porPagamento()) {
            texto.append(row.formaPagamento()).append(" | ").append(row.quantidadeVendas())
                    .append(" venda(s) | ").append(moeda.format(row.total())).append('\n');
        }
        texto.append("\nTOP 10 PRODUTOS POR FATURAMENTO\n");
        for (RankingProdutoRow row : resumo.topProdutos()) {
            texto.append(row.codigoBarras()).append(" | ").append(row.descricao()).append(" | Qtd: ")
                    .append(quantidade.format(row.quantidadeVendida())).append(" | ")
                    .append(moeda.format(row.faturamento())).append('\n');
        }
        return texto.toString();
    }

    private BigDecimal decimal(Object valor) {
        if (valor instanceof BigDecimal decimal) return decimal;
        if (valor instanceof Number numero) return new BigDecimal(numero.toString());
        return BigDecimal.ZERO;
    }
}
