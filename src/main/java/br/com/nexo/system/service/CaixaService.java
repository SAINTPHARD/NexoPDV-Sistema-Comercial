package br.com.nexo.system.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.MovimentacaoCaixa;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.MovimentacaoCaixaRepository;

/** Aplica as regras de abertura, movimentação e fechamento do caixa. */
@Service
public class CaixaService {
    private static final String ABERTO = "ABERTO";
    private static final String FECHADO = "FECHADO";
    private static final String SANGRIA = "SANGRIA";
    private static final String SUPRIMENTO = "SUPRIMENTO";
    private final CaixaRepository caixaRepository;
    private final MovimentacaoCaixaRepository movimentacaoRepository;

    /** Recebe os repositórios usados pelas operações transacionais. */
    public CaixaService(CaixaRepository caixaRepository, MovimentacaoCaixaRepository movimentacaoRepository) {
        this.caixaRepository = caixaRepository;
        this.movimentacaoRepository = movimentacaoRepository;
    }

    /** Localiza o turno aberto, se houver. */
    @Transactional(readOnly = true)
    public Optional<Caixa> buscarCaixaAberto() {
        return caixaRepository.findFirstByStatusOrderByDataAberturaDesc(ABERTO);
    }

    /** Abre um turno com um valor inicial não negativo. */
    @Transactional
    public Caixa abrirCaixa(BigDecimal valorInicial) {
        validarValor(valorInicial, true);
        if (buscarCaixaAberto().isPresent()) {
            throw new IllegalStateException("Já existe um caixa aberto.");
        }
        Caixa caixa = new Caixa();
        caixa.setDataAbertura(LocalDateTime.now());
        caixa.setValorInicial(valorInicial.setScale(2, RoundingMode.HALF_UP));
        caixa.setStatus(ABERTO);
        return caixaRepository.save(caixa);
    }

    /** Registra uma sangria ou suprimento no turno aberto. */
    @Transactional
    public MovimentacaoCaixa registrarMovimentacao(String tipo, BigDecimal valor, String observacao) {
        validarValor(valor, false);
        String tipoNormalizado = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!SANGRIA.equals(tipoNormalizado) && !SUPRIMENTO.equals(tipoNormalizado)) {
            throw new IllegalArgumentException("O tipo deve ser SANGRIA ou SUPRIMENTO.");
        }
        Caixa caixa = buscarCaixaAberto().orElseThrow(() -> new IllegalStateException("Não há caixa aberto."));
        MovimentacaoCaixa movimentacao = new MovimentacaoCaixa();
        movimentacao.setCaixa(caixa);
        movimentacao.setTipo(tipoNormalizado);
        movimentacao.setValor(valor.setScale(2, RoundingMode.HALF_UP));
        movimentacao.setObservacao(observacao == null || observacao.isBlank() ? null : observacao.trim());
        movimentacao.setDataHora(LocalDateTime.now());
        return movimentacaoRepository.save(movimentacao);
    }

    /** Calcula o balanço projetado antes da confirmação de fechamento. */
    @Transactional(readOnly = true)
    public ResumoFechamento preverFechamento(BigDecimal totalVendidoNoTurno, int quantidadeVendas) {
        validarValor(totalVendidoNoTurno, true);
        if (quantidadeVendas < 0) throw new IllegalArgumentException("A quantidade de vendas não pode ser negativa.");
        Caixa caixa = buscarCaixaAberto().orElseThrow(() -> new IllegalStateException("Não há caixa aberto."));
        return montarResumo(caixa, totalVendidoNoTurno, quantidadeVendas, LocalDateTime.now());
    }

    /** Fecha o turno e retorna os valores consolidados. */
    @Transactional
    public ResumoFechamento fecharCaixa(BigDecimal totalVendidoNoTurno, int quantidadeVendas) {
        validarValor(totalVendidoNoTurno, true);
        if (quantidadeVendas < 0) {
            throw new IllegalArgumentException("A quantidade de vendas não pode ser negativa.");
        }
        Caixa caixa = buscarCaixaAberto().orElseThrow(() -> new IllegalStateException("Não há caixa aberto."));
        LocalDateTime fechamento = LocalDateTime.now();
        ResumoFechamento resumo = montarResumo(caixa, totalVendidoNoTurno, quantidadeVendas, fechamento);
        caixa.setDataFechamento(fechamento);
        caixa.setValorFechamento(resumo.saldoFinal());
        caixa.setStatus(FECHADO);
        caixaRepository.save(caixa);
        return resumo;
    }

    /** Soma entradas e saídas e calcula o saldo projetado do turno. */
    private ResumoFechamento montarResumo(Caixa caixa, BigDecimal totalVendidoNoTurno, int quantidadeVendas, LocalDateTime dataFechamento) {
        List<MovimentacaoCaixa> movimentacoes = List.copyOf(
                movimentacaoRepository.findByCaixaIdOrderByDataHoraAsc(caixa.getId()));
        BigDecimal suprimentos = somarTipo(movimentacoes, SUPRIMENTO);
        BigDecimal sangrias = somarTipo(movimentacoes, SANGRIA);
        BigDecimal inicial = caixa.getValorInicial().setScale(2, RoundingMode.HALF_UP);
        BigDecimal vendas = totalVendidoNoTurno.setScale(2, RoundingMode.HALF_UP);
        BigDecimal saldo = inicial.add(vendas).add(suprimentos).subtract(sangrias).setScale(2, RoundingMode.HALF_UP);
        return new ResumoFechamento(caixa.getId(), caixa.getDataAbertura(), dataFechamento, inicial, vendas,
                quantidadeVendas, suprimentos, sangrias, saldo, movimentacoes);
    }

    /** Soma os valores do extrato que correspondem a um tipo. */
    private BigDecimal somarTipo(List<MovimentacaoCaixa> movimentacoes, String tipo) {
        return movimentacoes.stream().filter(movimentacao -> tipo.equals(movimentacao.getTipo())).map(MovimentacaoCaixa::getValor).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    /** Valida montantes positivos ou não negativos conforme a operação. */
    private void validarValor(BigDecimal valor, boolean permiteZero) {
        if (valor == null || (permiteZero ? valor.signum() < 0 : valor.signum() <= 0)) {
            throw new IllegalArgumentException(permiteZero ? "Informe um valor não negativo." : "Informe um valor maior que zero.");
        }
    }

    /** Representa o resumo financeiro apresentado no fechamento. */
    public record ResumoFechamento(Long caixaId, LocalDateTime dataAbertura, LocalDateTime dataFechamento,
                                   BigDecimal fundoInicial, BigDecimal totalVendas, int quantidadeVendas,
                                   BigDecimal totalSuprimentos, BigDecimal totalSangrias, BigDecimal saldoFinal,
                                   List<MovimentacaoCaixa> movimentacoes) {
    }
}
