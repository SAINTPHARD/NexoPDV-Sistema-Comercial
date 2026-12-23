package br.com.nexo.system.service;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.MovimentacaoCaixa;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.MovimentacaoCaixaRepository;
import br.com.nexo.system.repository.VendaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aplica as regras de abertura, movimentação e conciliação física do caixa. */
@Service
public class CaixaService {
    private static final String ABERTO = "ABERTO";
    private static final String FECHADO = "FECHADO";
    private static final String SANGRIA = "SANGRIA";
    private static final String SUPRIMENTO = "SUPRIMENTO";

    private final CaixaRepository caixaRepository;
    private final MovimentacaoCaixaRepository movimentacaoRepository;
    private final VendaRepository vendaRepository;
    private final AuthService authService;

    public CaixaService(CaixaRepository caixaRepository, MovimentacaoCaixaRepository movimentacaoRepository,
            VendaRepository vendaRepository, AuthService authService) {
        this.caixaRepository = caixaRepository;
        this.movimentacaoRepository = movimentacaoRepository;
        this.vendaRepository = vendaRepository;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public Optional<Caixa> buscarCaixaAberto() {
        return caixaRepository.findFirstByStatusOrderByDataAberturaDesc(ABERTO);
    }

    @Transactional
    public Caixa abrirCaixa(BigDecimal valorInicial) {
        return abrirCaixaInterno(valorInicial, authService.exigirUsuarioLogado().getId());
    }

    /** Chamado com o ID obtido da sessão HTTP autenticada; nunca do corpo da requisição. */
    @Transactional
    public Caixa abrirCaixa(BigDecimal valorInicial, Long operadorId) {
        return abrirCaixaInterno(valorInicial, authService.exigirUsuarioAtivo(operadorId).getId());
    }

    private Caixa abrirCaixaInterno(BigDecimal valorInicial, Long operador) {
        BigDecimal inicial = validarValor(valorInicial, true);
        if (caixaRepository.bloquearCaixaAberto().isPresent()) throw new IllegalStateException("Já existe um caixa aberto.");
        Caixa caixa = new Caixa();
        caixa.setDataAbertura(LocalDateTime.now());
        caixa.setValorInicial(inicial);
        caixa.setStatus(ABERTO);
        caixa.setOperadorAberturaId(operador);
        try {
            // Quando ainda não há linha aberta, o índice único do banco também protege a corrida.
            return caixaRepository.saveAndFlush(caixa);
        } catch (DataIntegrityViolationException erro) {
            for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
                if (causa instanceof ConstraintViolationException violacao
                        && "ux_caixa_aberto_unico".equals(violacao.getConstraintName())) {
                    throw new IllegalStateException("Já existe um caixa aberto.", erro);
                }
            }
            throw erro;
        }
    }

    @Transactional
    public MovimentacaoCaixa registrarMovimentacao(String tipo, BigDecimal valor, String observacao) {
        BigDecimal valorValidado = validarValor(valor, false);
        Long operador = authService.exigirUsuarioLogado().getId();
        String normalizado = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!SANGRIA.equals(normalizado) && !SUPRIMENTO.equals(normalizado)) {
            throw new IllegalArgumentException("O tipo deve ser SANGRIA ou SUPRIMENTO.");
        }
        Caixa caixa = bloquearCaixa();
        if (SANGRIA.equals(normalizado) && montarResumo(caixa, LocalDateTime.now(), null).saldoFinal().compareTo(valorValidado) < 0) {
            throw new IllegalArgumentException("A sangria excede o saldo esperado em dinheiro.");
        }
        MovimentacaoCaixa movimento = new MovimentacaoCaixa();
        movimento.setCaixa(caixa);
        movimento.setTipo(normalizado);
        movimento.setValor(valorValidado);
        movimento.setObservacao(observacao == null || observacao.isBlank() ? null : observacao.trim());
        movimento.setDataHora(LocalDateTime.now());
        movimento.setOperadorId(operador);
        return movimentacaoRepository.save(movimento);
    }

    /** A prévia não é uma confirmação; os valores são recalculados sob bloqueio no fechamento. */
    @Transactional(readOnly = true)
    public ResumoFechamento preverFechamento() {
        Caixa caixa = buscarCaixaAberto().orElseThrow(() -> new IllegalStateException("Não há caixa aberto."));
        return montarResumo(caixa, LocalDateTime.now(), null);
    }

    @Transactional
    public ResumoFechamento fecharCaixa(ResumoFechamento previa, BigDecimal valorContado) {
        Objects.requireNonNull(previa, "Confira a prévia do fechamento.");
        BigDecimal contado = validarValor(valorContado, true);
        Long operador = authService.exigirUsuarioLogado().getId();
        Caixa caixa = bloquearCaixa();
        LocalDateTime agora = LocalDateTime.now();
        ResumoFechamento resumo = montarResumo(caixa, agora, contado);
        if (!Objects.equals(previa.caixaId(), caixa.getId())
                || previa.quantidadeVendas() != resumo.quantidadeVendas()
                || previa.totalVendas().compareTo(resumo.totalVendas()) != 0
                || previa.totalSuprimentos().compareTo(resumo.totalSuprimentos()) != 0
                || previa.totalSangrias().compareTo(resumo.totalSangrias()) != 0
                || previa.movimentacoes().size() != resumo.movimentacoes().size()) {
            throw new IllegalStateException("O turno mudou durante a conferência. Abra uma nova prévia.");
        }
        caixa.setDataFechamento(agora);
        caixa.setValorFechamento(resumo.saldoFinal());
        caixa.registrarContagem(contado, resumo.saldoFinal());
        caixa.setOperadorFechamentoId(operador);
        caixa.setStatus(FECHADO);
        caixaRepository.save(caixa);
        return resumo;
    }

    private Caixa bloquearCaixa() {
        return caixaRepository.bloquearCaixaAberto().orElseThrow(() -> new IllegalStateException("Não há caixa aberto."));
    }

    private ResumoFechamento montarResumo(Caixa caixa, LocalDateTime dataFechamento, BigDecimal contado) {
        List<MovimentacaoCaixa> movimentos = List.copyOf(
                movimentacaoRepository.findByCaixaIdOrderByDataHoraAsc(caixa.getId()));
        BigDecimal suprimentos = somarTipo(movimentos, SUPRIMENTO);
        BigDecimal sangrias = somarTipo(movimentos, SANGRIA);
        BigDecimal vendas = vendaRepository.somarVendasEmDinheiroDoCaixa(caixa.getId()).setScale(2);
        int quantidadeVendas = vendaRepository.contarVendasDoCaixa(caixa.getId());
        BigDecimal inicial = caixa.getValorInicial().setScale(2);
        BigDecimal saldo = inicial.add(vendas).add(suprimentos).subtract(sangrias);
        return new ResumoFechamento(caixa.getId(), caixa.getDataAbertura(), dataFechamento, inicial, vendas,
                quantidadeVendas, suprimentos, sangrias, saldo, contado,
                contado == null ? null : contado.subtract(saldo), movimentos);
    }

    private BigDecimal somarTipo(List<MovimentacaoCaixa> movimentos, String tipo) {
        return movimentos.stream().filter(m -> tipo.equals(m.getTipo())).map(MovimentacaoCaixa::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }

    private BigDecimal validarValor(BigDecimal valor, boolean permiteZero) {
        if (valor == null || (permiteZero ? valor.signum() < 0 : valor.signum() <= 0)) {
            throw new IllegalArgumentException(permiteZero ? "Informe um valor não negativo." : "Informe um valor maior que zero.");
        }
        try {
            BigDecimal normalizado = valor.setScale(2, RoundingMode.UNNECESSARY);
            if (normalizado.precision() > 12) throw new ArithmeticException();
            return normalizado;
        } catch (ArithmeticException erro) {
            throw new IllegalArgumentException("Valor monetário fora dos limites permitidos.");
        }
    }

    public record ResumoFechamento(Long caixaId, LocalDateTime dataAbertura, LocalDateTime dataFechamento,
            BigDecimal fundoInicial, BigDecimal totalVendas, int quantidadeVendas, BigDecimal totalSuprimentos,
            BigDecimal totalSangrias, BigDecimal saldoFinal, BigDecimal valorContado, BigDecimal diferenca,
            List<MovimentacaoCaixa> movimentacoes) { }
}
