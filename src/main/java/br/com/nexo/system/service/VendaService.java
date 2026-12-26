package br.com.nexo.system.service;

import br.com.nexo.system.domain.*;
import br.com.nexo.system.dto.ItemCupomRow;
import br.com.nexo.system.dto.FinalizacaoVenda;
import br.com.nexo.system.dto.VendaConfirmada;
import br.com.nexo.system.dto.VendaHistoricoDto;
import br.com.nexo.system.repository.CaixaRepository;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.VendaRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aplica as invariantes da venda e grava estoque e itens na mesma transação. */
@Service
public class VendaService {
    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;
    private final CaixaRepository caixaRepository;
    private final AuthService authService;

    public VendaService(VendaRepository vendaRepository, ProdutoRepository produtoRepository,
            CaixaRepository caixaRepository, AuthService authService) {
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
        this.caixaRepository = caixaRepository;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public List<Venda> listarUltimasVendas() {
        var ids = vendaRepository.findIdsUltimasVendas(PageRequest.of(0, 50));
        return ids.isEmpty() ? List.of() : vendaRepository.findVendasComItens(ids);
    }

    /** Histórico limitado, filtrado no banco e opcionalmente restrito ao operador autenticado. */
    @Transactional(readOnly = true)
    public List<VendaHistoricoDto> listarHistoricoWeb(Long vendaId, LocalDate inicio, LocalDate fim, Long operadorId) {
        if (vendaId != null && vendaId <= 0) {
            throw new IllegalArgumentException("O identificador da venda deve ser positivo.");
        }
        if (inicio != null && fim != null && inicio.isAfter(fim)) {
            throw new IllegalArgumentException("A data inicial não pode ser posterior à data final.");
        }
        if (LocalDate.MAX.equals(fim)) {
            throw new IllegalArgumentException("A data final está fora do intervalo permitido.");
        }
        ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
        LocalDateTime inicioInclusivo = inicio == null ? null : inicio.atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime fimExclusivo = fim == null ? null : fim.plusDays(1).atStartOfDay(saoPaulo).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var ids = vendaRepository.findIdsHistoricoWeb(vendaId, inicioInclusivo, fimExclusivo,
                operadorId, PageRequest.of(0, 50));
        return ids.isEmpty() ? List.of() : vendaRepository.findVendasComItens(ids).stream()
                .map(VendaHistoricoDto::de).toList();
    }

    @Transactional
    public Venda finalizarVenda(List<ItemCupomRow> linhas, BigDecimal valorPago,
            String formaPagamento, String cpfCliente) {
        // Mantém contrato desktop e a sessão JavaFX apenas nesta entrada.
        Usuario operador = authService.exigirUsuarioLogado();
        FormaPagamento pagamento = FormaPagamento.de(formaPagamento);
        BigDecimal pago = validarValorPago(valorPago);
        String documento = normalizarDocumento(cpfCliente);
        Caixa caixa = bloquearCaixa();
        return finalizarInterno(linhas, pago, pagamento, documento, operador, caixa, null);
    }

    /** Consulta durável, inclusive após reinício do servidor ou encerramento do turno. */
    @Transactional
    public VendaHistoricoDto cancelarVendaWeb(Long vendaId, String motivo, Long operadorId) {
        authService.exigirUsuarioAtivo(operadorId);
        if (vendaId == null || vendaId <= 0) throw new IllegalArgumentException("Informe uma venda vÃ¡lida.");
        String justificativa = motivo == null ? "" : motivo.trim();
        if (justificativa.isEmpty() || justificativa.length() > 500) {
            throw new IllegalArgumentException("Informe um motivo de cancelamento com atÃ© 500 caracteres.");
        }
        Venda venda = vendaRepository.bloquearPorId(vendaId)
                .orElseThrow(() -> new IllegalArgumentException("Venda nÃ£o encontrada."));
        if (!"CONCLUIDA".equals(venda.getStatus())) {
            throw new IllegalStateException("Somente vendas concluÃ­das podem ser canceladas.");
        }

        if (venda.getItens().stream().anyMatch(item -> item.getProduto() == null)) {
            throw new IllegalStateException("HÃ¡ item sem produto associado; o estoque nÃ£o pode ser restaurado com seguranÃ§a.");
        }
        Map<Long, BigDecimal> quantidades = venda.getItens().stream()
                .collect(Collectors.toMap(item -> item.getProduto().getId(), ItemVenda::getQuantidade, BigDecimal::add));
        quantidades.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entrada -> {
            Produto produto = produtoRepository.bloquearPorId(entrada.getKey())
                    .orElseThrow(() -> new IllegalStateException("Produto da venda nÃ£o encontrado para devoluÃ§Ã£o ao estoque."));
            produto.setEstoqueAtual(produto.getEstoqueAtual().add(entrada.getValue()));
        });
        venda.cancelar(justificativa, LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS), operadorId);
        vendaRepository.saveAndFlush(venda);
        return VendaHistoricoDto.de(venda);
    }

    @Transactional(readOnly = true)
    public Optional<VendaConfirmada> consultarConfirmacao(UUID chave, Long operadorId) {
        authService.exigirUsuarioAtivo(operadorId);
        if (chave == null) throw new IllegalArgumentException("Chave de finalização obrigatória.");
        return vendaRepository.buscarConfirmacaoWeb(chave, operadorId).map(VendaConfirmada::de);
    }

    /** A mesma chave só pode confirmar a mesma versão, turno e pagamento. */
    @Transactional(readOnly = true)
    public Optional<VendaConfirmada> repetirFinalizacao(FinalizacaoVenda dados, Long operadorId) {
        authService.exigirUsuarioAtivo(operadorId);
        PagamentoValidado pagamento = validarFinalizacao(dados);
        return consultarRepeticao(dados, pagamento, operadorId);
    }

    @Transactional
    public VendaConfirmada finalizarVendaWeb(List<ItemCupomRow> linhas, FinalizacaoVenda dados, Long operadorId) {
        Usuario operador = authService.exigirUsuarioAtivo(operadorId);
        PagamentoValidado pagamento = validarFinalizacao(dados);
        var existente = consultarRepeticao(dados, pagamento, operadorId);
        if (existente.isPresent()) return existente.get();

        // A trava do turno serializa venda, fechamento e outras operações do mesmo caixa.
        // Releia a chave após adquirir a trava: outra requisição pode ter acabado de confirmar.
        var bloqueado = caixaRepository.bloquearCaixaAberto();
        existente = consultarRepeticao(dados, pagamento, operadorId);
        if (existente.isPresent()) return existente.get();
        Caixa caixa = bloqueado.orElseThrow(() -> new IllegalStateException("Não há caixa aberto para registrar a venda."));
        if (!Objects.equals(caixa.getId(), dados.caixaId())) {
            throw new IllegalStateException("O turno mudou. Não foi possível finalizar a venda.");
        }
        Venda venda = finalizarInterno(linhas, pagamento.valor(), pagamento.forma(), null, operador, caixa, dados);
        // O retorno ao controlador ocorre apenas após o commit da transação pelo proxy Spring.
        return VendaConfirmada.de(venda);
    }

    private Caixa bloquearCaixa() {
        return caixaRepository.bloquearCaixaAberto()
                .orElseThrow(() -> new IllegalStateException("Não há caixa aberto para registrar a venda."));
    }

    private static BigDecimal validarValorPago(BigDecimal valorPago) {
        BigDecimal pago = RegrasItemVenda.valorExato(valorPago, 2, 10, "Valor recebido");
        if (pago.signum() < 0) throw new IllegalArgumentException("Informe um valor recebido válido.");
        return pago;
    }

    private static PagamentoValidado validarFinalizacao(FinalizacaoVenda dados) {
        if (dados == null || dados.chave() == null || dados.caixaId() == null || dados.caixaId() <= 0
                || dados.versao() == null || dados.versao() < 1) {
            throw new IllegalArgumentException("Informe a chave, o turno e a versão do carrinho.");
        }
        if (!Boolean.TRUE.equals(dados.recebimentoConfirmado())) {
            throw new IllegalArgumentException("Confirme o recebimento antes de registrar a venda.");
        }
        return new PagamentoValidado(FormaPagamento.de(dados.formaPagamento()), validarValorPago(dados.valorPago()));
    }

    private Optional<VendaConfirmada> consultarRepeticao(FinalizacaoVenda dados, PagamentoValidado pagamento, Long operadorId) {
        return vendaRepository.buscarConfirmacaoWeb(dados.chave(), operadorId).map(venda -> {
            if (!Objects.equals(venda.getCaixaId(), dados.caixaId())
                    || !Objects.equals(venda.getVersaoCarrinho(), dados.versao())
                    || !venda.getFormaPagamento().equals(pagamento.forma().descricao())
                    || venda.getValorPago().compareTo(pagamento.valor()) != 0) {
                throw new IllegalStateException("Esta chave já confirma uma venda com dados diferentes. Consulte a confirmação.");
            }
            return VendaConfirmada.de(venda);
        });
    }

    private record PagamentoValidado(FormaPagamento forma, BigDecimal valor) {}

    private Venda finalizarInterno(List<ItemCupomRow> linhas, BigDecimal pago, FormaPagamento pagamento,
                                  String documento, Usuario operador, Caixa caixa, FinalizacaoVenda dados) {
        if (linhas == null || linhas.isEmpty()) throw new IllegalArgumentException("A venda precisa ter pelo menos um item.");
        Venda venda = new Venda();
        venda.setDataHora((dados == null ? LocalDateTime.now() : LocalDateTime.now(ZoneOffset.UTC))
                .truncatedTo(ChronoUnit.MICROS));
        venda.setCaixaId(caixa.getId());
        venda.setFormaPagamento(pagamento.descricao());
        venda.setCpfCliente(documento);
        venda.setStatus("CONCLUIDA");
        venda.registrarOperador(operador);
        if (dados != null) venda.registrarFinalizacaoWeb(dados.chave(), dados.versao());

        BigDecimal total = BigDecimal.ZERO;
        for (ItemCupomRow linha : linhas) {
            if (linha == null || linha.produtoId() == null) throw new IllegalArgumentException("Produto inválido.");
            BigDecimal quantidade = RegrasItemVenda.validarQuantidade(linha.quantidade());
            Produto produto = produtoRepository.bloquearPorId(linha.produtoId())
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
            if (!Boolean.TRUE.equals(produto.getAtivo())) throw new IllegalStateException("Produto inativo: " + produto.getDescricao());
            BigDecimal preco = RegrasItemVenda.validarPreco(produto.getPrecoVenda());
            if (linha.unitario() == null || preco.compareTo(linha.unitario()) != 0) {
                throw new IllegalStateException("Preço atualizado. Remova e adicione novamente: " + produto.getDescricao());
            }
            BigDecimal subtotal = RegrasItemVenda.subtotal(preco, quantidade);
            if (linha.subtotal() == null || subtotal.compareTo(linha.subtotal()) != 0) {
                throw new IllegalArgumentException("Subtotal incompatível com o preço e a quantidade.");
            }

            BigDecimal estoque = produto.getEstoqueAtual();
            if (estoque == null || estoque.compareTo(quantidade) < 0) {
                throw new IllegalStateException("Estoque insuficiente para: " + produto.getDescricao());
            }
            produto.setEstoqueAtual(estoque.subtract(quantidade));

            ItemVenda item = new ItemVenda();
            item.setProduto(produto);
            item.registrarProduto(produto);
            item.setQuantidade(quantidade);
            item.setPrecoUnitario(preco);
            item.setSubtotal(subtotal);
            venda.adicionarItem(item);
            total = total.add(subtotal);
        }

        total = RegrasItemVenda.valorExato(total, 2, 10, "Total da venda");
        if (pago.compareTo(total) < 0) throw new IllegalArgumentException("O valor recebido é menor que o total da venda.");
        if (pagamento != FormaPagamento.DINHEIRO && pago.compareTo(total) != 0) {
            throw new IllegalArgumentException("PIX e cartão devem ter valor igual ao total, sem troco.");
        }
        venda.setValorTotal(total);
        venda.setValorPago(pago);
        venda.setTroco(pago.subtract(total));
        return vendaRepository.saveAndFlush(venda);
    }

    private static String normalizarDocumento(String documento) {
        if (documento == null || documento.isBlank()) return null;
        String digitos = documento.trim().replaceAll("[.\\-/\\s]", "");
        if (!digitos.matches("\\d{11}|\\d{14}")) {
            throw new IllegalArgumentException("Informe CPF (11 dígitos) ou CNPJ (14 dígitos).");
        }
        return digitos;
    }
}
