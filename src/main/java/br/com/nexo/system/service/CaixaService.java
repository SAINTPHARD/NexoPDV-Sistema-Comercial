package br.com.nexo.system.service;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.MovimentacaoCaixa;
import br.com.nexo.system.dto.MovimentoCaixaDto;
import br.com.nexo.system.dto.ResumoTurnoDto;
import br.com.nexo.system.dto.ResumoTurnoDto.TotalPagamento;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.MovimentacaoCaixaRepository;
import br.com.nexo.system.repository.VendaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Comparator;
import java.util.UUID;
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

    @Transactional
    public Caixa abrirCaixaWeb(BigDecimal valorInicial, Long operadorId, UUID chave) {
        if (chave == null) throw new IllegalArgumentException("Informe a chave da abertura do caixa.");
        Long operador = authService.exigirUsuarioAtivo(operadorId).getId();
        BigDecimal inicial = validarValor(valorInicial, true);
        var anterior = caixaRepository.findByChaveAbertura(chave);
        if (anterior.isPresent()) return validarRepeticaoAbertura(anterior.get(), operador, inicial);
        Caixa caixa = abrirCaixaInterno(inicial, operador);
        caixa.setDataAbertura(LocalDateTime.now(ZoneOffset.UTC));
        caixa.setChaveAbertura(chave);
        return caixaRepository.saveAndFlush(caixa);
    }

    private static Caixa validarRepeticaoAbertura(Caixa anterior, Long operador, BigDecimal inicial) {
        if (!Objects.equals(anterior.getOperadorAberturaId(), operador)
                || anterior.getValorInicial().compareTo(inicial) != 0) {
            throw new IllegalStateException("Esta chave jÃ¡ pertence a outra abertura de caixa.");
        }
        return anterior;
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
                        && ("ux_caixa_aberto_unico".equals(violacao.getConstraintName())
                        || (violacao.getConstraintName() == null && "23505".equals(violacao.getSQLState())))) {
                    throw new IllegalStateException("Já existe um caixa aberto.", erro);
                }
            }
            throw erro;
        }
    }

    @Transactional
    public MovimentacaoCaixa registrarMovimentacao(String tipo, BigDecimal valor, String observacao) {
        Long operador = authService.exigirUsuarioLogado().getId();
        return registrarMovimentacaoInterna(bloquearCaixa(), validarTipo(tipo), validarValor(valor, false),
                normalizarObservacao(observacao), operador, null);
    }

    /** Bloqueia o turno informado, inclusive se já encerrado, para permitir replay seguro. */
    @Transactional
    public MovimentoCaixaDto registrarMovimentacaoWeb(Long caixaId, UUID chave, String tipo, BigDecimal valor,
            String observacao, Long operadorId) {
        Long operador = authService.exigirUsuarioAtivo(operadorId).getId();
        if (chave == null) throw new IllegalArgumentException("Informe a chave da movimentação.");
        String normalizado = validarTipo(tipo);
        BigDecimal quantia = validarValor(valor, false);
        String motivo = normalizarObservacao(observacao);
        if (motivo != null && motivo.length() > 500) throw new IllegalArgumentException("Observação limitada a 500 caracteres.");
        Caixa caixa = bloquearTurno(caixaId);
        var anterior = movimentacaoRepository.findByCaixaIdAndChaveOperacao(caixaId, chave);
        if (anterior.isPresent()) {
            MovimentacaoCaixa m = anterior.get();
            if (!Objects.equals(m.getOperadorId(), operador) || !m.getTipo().equals(normalizado)
                    || m.getValor().compareTo(quantia) != 0 || !Objects.equals(m.getObservacao(), motivo)) {
                throw new IllegalStateException("Esta chave já pertence a outra movimentação.");
            }
            return MovimentoCaixaDto.de(m);
        }
        exigirAberto(caixa);
        return MovimentoCaixaDto.de(registrarMovimentacaoInterna(caixa, normalizado, quantia, motivo, operador, chave));
    }

    private MovimentacaoCaixa registrarMovimentacaoInterna(Caixa caixa, String tipo, BigDecimal valor,
            String motivo, Long operador, UUID chave) {
        BigDecimal saldo = montarResumo(caixa, LocalDateTime.now(), null).saldoFinal();
        if (SANGRIA.equals(tipo) && saldo.compareTo(valor) < 0) {
            throw new IllegalArgumentException("A sangria excede o saldo esperado em dinheiro.");
        }
        if (SUPRIMENTO.equals(tipo)) validarLimite(saldo.add(valor));
        MovimentacaoCaixa movimento = new MovimentacaoCaixa();
        movimento.setCaixa(caixa);
        movimento.setTipo(tipo);
        movimento.setValor(valor);
        movimento.setObservacao(motivo);
        movimento.setDataHora((chave == null ? LocalDateTime.now() : LocalDateTime.now(ZoneOffset.UTC))
                .truncatedTo(ChronoUnit.MICROS));
        movimento.setOperadorId(operador);
        movimento.setChaveOperacao(chave);
        return movimentacaoRepository.saveAndFlush(movimento);
    }

    private static String validarTipo(String tipo) {
        String normalizado = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!SANGRIA.equals(normalizado) && !SUPRIMENTO.equals(normalizado)) {
            throw new IllegalArgumentException("O tipo deve ser SANGRIA ou SUPRIMENTO.");
        }
        return normalizado;
    }

    private static String normalizarObservacao(String observacao) {
        return observacao == null || observacao.isBlank() ? null : observacao.trim();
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
        encerrar(caixa, resumo, contado, operador, null, null);
        return resumo;
    }

    /** Prévia consistente: o mesmo bloqueio de linha é usado por venda e movimentação. */
    @Transactional(readOnly = true)
    public Optional<Long> ultimoTurnoId() {
        return caixaRepository.findFirstByStatusOrderByDataAberturaDesc(FECHADO).map(Caixa::getId);
    }

    @Transactional
    public ResumoTurnoDto consultarTurnoWeb(Long caixaId, Long operadorId) {
        authService.exigirUsuarioAtivo(operadorId);
        return resumoWeb(bloquearTurno(caixaId));
    }

    @Transactional
    public ResumoTurnoDto fecharCaixaWeb(Long caixaId, UUID chave, String versao, BigDecimal valorContado, Long operadorId) {
        Long operador = authService.exigirUsuarioAtivo(operadorId).getId();
        if (chave == null || versao == null || !versao.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Informe a chave e a versão da conferência.");
        }
        BigDecimal contado = validarValor(valorContado, true);
        Caixa caixa = bloquearTurno(caixaId);
        if (FECHADO.equals(caixa.getStatus())) {
            if (chave.equals(caixa.getChaveFechamento()) && versao.equals(caixa.getVersaoFechamento())
                    && Objects.equals(operador, caixa.getOperadorFechamentoId())
                    && caixa.getValorContado() != null && contado.compareTo(caixa.getValorContado()) == 0) {
                return resumoWeb(caixa);
            }
            throw new IllegalStateException("Este turno já foi encerrado. Consulte o resumo registrado.");
        }
        exigirAberto(caixa);
        ResumoTurnoDto atual = resumoWeb(caixa);
        if (!versao.equals(atual.versao())) throw new IllegalStateException("O turno mudou durante a conferência. Abra uma nova prévia.");
        ResumoFechamento resumo = montarResumo(caixa, LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS), contado);
        encerrar(caixa, resumo, contado, operador, chave, versao);
        return resumoWeb(caixa);
    }

    private void encerrar(Caixa caixa, ResumoFechamento resumo, BigDecimal contado, Long operador, UUID chave, String versao) {
        validarLimite(resumo.saldoFinal());
        validarLimite(resumo.diferenca());
        caixa.setDataFechamento(resumo.dataFechamento());
        caixa.setValorFechamento(resumo.saldoFinal());
        caixa.registrarContagem(contado, resumo.saldoFinal());
        caixa.setOperadorFechamentoId(operador);
        caixa.setStatus(FECHADO);
        if (chave != null) caixa.registrarFechamentoWeb(chave, versao);
        caixaRepository.saveAndFlush(caixa);
    }

    private Caixa bloquearTurno(Long caixaId) {
        if (caixaId == null || caixaId <= 0) throw new IllegalArgumentException("Informe um turno válido.");
        return caixaRepository.bloquearPorId(caixaId).orElseThrow(() -> new IllegalStateException("Turno não encontrado."));
    }

    private static void exigirAberto(Caixa caixa) {
        if (!ABERTO.equals(caixa.getStatus())) throw new IllegalStateException("Este turno não está aberto.");
    }

    private ResumoTurnoDto resumoWeb(Caixa caixa) {
        boolean fechado = FECHADO.equals(caixa.getStatus());
        var base = montarResumo(caixa, caixa.getDataFechamento(), caixa.getValorContado());
        var pagamentos = vendaRepository.resumirPagamentosDoCaixa(caixa.getId()).stream()
                .map(r -> new TotalPagamento((String) r[0], ((Number) r[1]).longValue(), ((BigDecimal) r[2]).setScale(2)))
                .toList();
        BigDecimal total = pagamentos.stream().map(TotalPagamento::total).reduce(new BigDecimal("0.00"), BigDecimal::add);
        var movimentos = base.movimentacoes().stream().map(MovimentoCaixaDto::de)
                .sorted(Comparator.comparing(MovimentoCaixaDto::dataHora).thenComparing(MovimentoCaixaDto::id)).toList();
        // O hash é apenas um identificador de revisão: o servidor recalcula os valores sob trava.
        String versao = fechado ? caixa.getVersaoFechamento() : calcularVersao(base, pagamentos, movimentos);
        return new ResumoTurnoDto(caixa.getId(), caixa.getStatus(), caixa.getDataAbertura(), caixa.getDataFechamento(),
                caixa.getOperadorAberturaId(), caixa.getOperadorFechamentoId(), base.fundoInicial(), base.totalVendas(),
                total, base.quantidadeVendas(), pagamentos, base.totalSuprimentos(), base.totalSangrias(),
                fechado ? caixa.getValorFechamento() : base.saldoFinal(), caixa.getValorContado(), caixa.getDiferencaCaixa(),
                movimentos, versao, caixa.getChaveFechamento());
    }

    private static String calcularVersao(ResumoFechamento resumo, List<TotalPagamento> pagamentos, List<MovimentoCaixaDto> movimentos) {
        // Identificadores de movimentos, valores e formas de pagamento determinam a revisão.
        StringBuilder dados = new StringBuilder().append(resumo.caixaId()).append('|').append(resumo.fundoInicial())
                .append('|').append(resumo.saldoFinal()).append('|').append(resumo.quantidadeVendas());
        pagamentos.forEach(p -> dados.append('|').append(p.forma()).append(':').append(p.quantidade()).append(':').append(p.total()));
        movimentos.forEach(m -> dados.append('|').append(m.id()).append(':').append(m.tipo()).append(':').append(m.valor()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(dados.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException erro) {
            throw new IllegalStateException("Não foi possível identificar a revisão da conferência.", erro);
        }
    }

    private static void validarLimite(BigDecimal valor) {
        if (valor == null || valor.scale() > 2 || valor.precision() > 12)
            throw new IllegalArgumentException("Saldo ou diferença fora dos limites monetários permitidos.");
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
