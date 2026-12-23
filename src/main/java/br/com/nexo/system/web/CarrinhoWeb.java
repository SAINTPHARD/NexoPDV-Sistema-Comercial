package br.com.nexo.system.web;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.dto.ItemCupomRow;
import br.com.nexo.system.dto.FinalizacaoVenda;
import br.com.nexo.system.dto.VendaConfirmada;
import br.com.nexo.system.dto.ResumoTurnoDto;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.RegrasItemVenda;
import br.com.nexo.system.service.VendaService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

/** Rascunho em memória por sessão HTTP. Não reserva estoque e não representa uma venda persistida. */
@Component
@Profile("web")
@SessionScope
public class CarrinhoWeb {
    private static final int MAX_ITENS = 500;
    private final CaixaService caixas;
    private final ProdutoRepository produtos;
    private final VendaService vendas;
    private final List<ItemCupomRow> linhas = new ArrayList<>();
    private Long usuarioId;
    private Long caixaId;
    private UUID chaveFinalizacao;
    private long versao;
    private int proximoNumero = 1;

    public CarrinhoWeb(CaixaService caixas, ProdutoRepository produtos, VendaService vendas) {
        this.caixas = caixas;
        this.produtos = produtos;
        this.vendas = vendas;
    }

    public synchronized CarrinhoDto consultar(Long operadorId) {
        conferirUsuario(operadorId);
        return resposta(caixaAtual());
    }

    public synchronized CarrinhoDto adicionar(Long operadorId, Long caixaEsperado, Long versaoEsperada,
                                              Long produtoId, String quantidade, String entrada) {
        conferirUsuario(operadorId);
        conferirVersao(versaoEsperada);
        Long atual = caixaAtual();
        conferirTurno(atual, caixaEsperado);
        if (linhas.size() >= MAX_ITENS) throw new IllegalStateException("Limite de 500 linhas no carrinho.");
        Produto produto;
        BigDecimal qtd;
        if (produtoId != null && entrada == null && produtoId > 0) {
            qtd = RegrasItemVenda.interpretarQuantidade(quantidade);
            produto = produtos.findById(produtoId)
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        } else if (produtoId == null && entrada != null && quantidade == null) {
            var codigo = RegrasItemVenda.interpretarCodigo(entrada);
            qtd = codigo.quantidade();
            produto = produtos.findByCodigoBarrasAndAtivoTrue(codigo.codigo())
                    .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado."));
        } else {
            throw new IllegalArgumentException("Informe o produto e a quantidade, ou o código de barras.");
        }
        ItemCupomRow linha = RegrasItemVenda.criarLinha(proximoNumero, produto, qtd, linhas);
        if (linhas.isEmpty()) chaveFinalizacao = UUID.randomUUID();
        linhas.add(linha);
        proximoNumero++;
        caixaId = atual;
        versao++;
        return resposta(atual);
    }

    public synchronized CarrinhoDto remover(Long operadorId, Long versaoEsperada, int numero) {
        conferirUsuario(operadorId);
        conferirVersao(versaoEsperada);
        Long atual = caixaAtual();
        conferirTurno(atual, caixaId);
        if (!linhas.removeIf(linha -> linha.numero() == numero)) {
            throw new IllegalArgumentException("Item não encontrado no carrinho.");
        }
        if (linhas.isEmpty()) {
            caixaId = null;
            chaveFinalizacao = null;
        }
        versao++;
        return resposta(atual);
    }

    /** Também permite descartar o rascunho de um turno fechado, mediante ação explícita. */
    public synchronized CarrinhoDto limpar(Long operadorId, Long versaoEsperada) {
        conferirUsuario(operadorId);
        conferirVersao(versaoEsperada);
        Long atual = caixaAtual();
        descartar();
        return resposta(atual);
    }

    /** Reenvio seguro: consulta a confirmação persistida antes de exigir um rascunho em memória. */
    public synchronized VendaConfirmada finalizar(Long operadorId, FinalizacaoVenda dados) {
        conferirUsuario(operadorId);
        var repetida = vendas.repetirFinalizacao(dados, operadorId);
        if (repetida.isPresent()) {
            if (Objects.equals(chaveFinalizacao, dados.chave())) descartar();
            return repetida.get();
        }
        conferirVersao(dados.versao());
        if (linhas.isEmpty() || chaveFinalizacao == null || !chaveFinalizacao.equals(dados.chave())) {
            throw new IllegalStateException("O carrinho mudou ou expirou. Consulte a confirmação antes de tentar outra venda.");
        }
        if (!Objects.equals(caixaId, dados.caixaId())) {
            throw new IllegalStateException("O carrinho pertence a outro turno.");
        }
        // A validação efetiva do turno, do preço e do estoque é feita sob bloqueio no VendaService.
        // Não limpe as linhas enquanto o commit não tiver sido confirmado pelo proxy transacional.
        VendaConfirmada confirmada = vendas.finalizarVendaWeb(List.copyOf(linhas), dados, operadorId);
        descartar();
        return confirmada;
    }

    /** Mesmo mutex de sessão que a finalização: não feche com rascunho deste turno pendente. */
    public synchronized ResumoTurnoDto fecharCaixa(Long operadorId, Long turno, UUID chave, String versao, BigDecimal contado) {
        conferirUsuario(operadorId);
        if (!linhas.isEmpty() && Objects.equals(caixaId, turno)) {
            throw new IllegalStateException("Finalize ou descarte o carrinho deste turno antes de fechar o caixa.");
        }
        return caixas.fecharCaixaWeb(turno, chave, versao, contado, operadorId);
    }

    private void descartar() {
        linhas.clear();
        caixaId = null;
        chaveFinalizacao = null;
        versao++;
    }

    private void conferirUsuario(Long operadorId) {
        if (operadorId == null) throw new IllegalArgumentException("Operador inválido.");
        if (!Objects.equals(usuarioId, operadorId)) {
            if (usuarioId != null) versao++;
            usuarioId = operadorId;
            linhas.clear();
            caixaId = null;
            chaveFinalizacao = null;
        }
    }

    private void conferirVersao(Long esperada) {
        if (esperada == null) throw new IllegalArgumentException("Informe a versão do carrinho.");
        if (esperada != versao) throw new IllegalStateException("Carrinho atualizado em outra aba. Confira os itens e tente novamente.");
    }

    private Long caixaAtual() {
        return caixas.buscarCaixaAberto().map(Caixa::getId).orElse(null);
    }

    private void conferirTurno(Long atual, Long esperado) {
        if (atual == null) throw new IllegalStateException("Não há caixa aberto.");
        if (!Objects.equals(atual, esperado) || (caixaId != null && !Objects.equals(caixaId, atual))) {
            throw new IllegalStateException("O turno mudou. Atualize o caixa e descarte o carrinho anterior se necessário.");
        }
    }

    private CarrinhoDto resposta(Long atual) {
        return new CarrinhoDto(caixaId, atual, atual != null && (caixaId == null || Objects.equals(caixaId, atual)),
                versao, chaveFinalizacao, List.copyOf(linhas), RegrasItemVenda.total(linhas));
    }

    public record CarrinhoDto(Long caixaId, Long caixaAtualId, boolean turnoValido,
                             long versao, UUID chaveFinalizacao, List<ItemCupomRow> itens, BigDecimal total) {}
}
