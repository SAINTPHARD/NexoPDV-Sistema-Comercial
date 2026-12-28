package br.com.nexo.system.web;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.dto.FinalizacaoVenda;
import br.com.nexo.system.dto.MovimentoCaixaDto;
import br.com.nexo.system.dto.ResumoTurnoDto;
import br.com.nexo.system.dto.VendaConfirmada;
import br.com.nexo.system.dto.VendaHistoricoDto;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.VendaService;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Operação do caixa, rascunho de venda e finalização transacional. */
@RestController
@RequestMapping("/api/v1")
@Profile("web")
public class WebOperacaoController {
    private final WebUsuarioDetailsService usuarios;
    private final UsuarioRepository cadastroUsuarios;
    private final CaixaService caixas;
    private final CarrinhoWeb carrinho;
    private final VendaService vendas;

    public WebOperacaoController(WebUsuarioDetailsService usuarios, UsuarioRepository cadastroUsuarios,
            CaixaService caixas, CarrinhoWeb carrinho, VendaService vendas) {
        this.usuarios = usuarios;
        this.cadastroUsuarios = cadastroUsuarios;
        this.caixas = caixas;
        this.carrinho = carrinho;
        this.vendas = vendas;
    }

    @GetMapping("/caixa")
    public CaixaDto caixa(Principal principal) {
        usuario(principal);
        return caixas.buscarCaixaAberto().map(this::dtoCaixa)
                .orElseGet(() -> new CaixaDto(null, "FECHADO", null, null, null, null));
    }

    @PostMapping("/caixa/abertura")
    @ResponseStatus(HttpStatus.CREATED)
    public CaixaDto abrir(Principal principal, @RequestBody AberturaDto entrada) {
        Usuario operador = usuario(principal);
        String valor = entrada.valorInicial();
        if (valor == null || !valor.strip().matches("[0-9]{1,10}([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException("Informe um fundo inicial não negativo, com até duas casas decimais.");
        }
        return dtoCaixa(caixas.abrirCaixaWeb(new BigDecimal(valor.strip().replace(',', '.')), operador.getId(), entrada.chave()));
    }

    private CaixaDto dtoCaixa(Caixa caixa) {
        String nomeOperador = caixa.getOperadorAberturaId() == null ? null
                : cadastroUsuarios.findById(caixa.getOperadorAberturaId()).map(Usuario::getNome).orElse(null);
        return CaixaDto.de(caixa, nomeOperador);
    }

    @GetMapping("/caixa/resumo")
    public ResumoTurnoDto resumoAtual(Principal principal) {
        Long operador = usuario(principal).getId();
        Long turno = caixas.buscarCaixaAberto().map(Caixa::getId).or(caixas::ultimoTurnoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return caixas.consultarTurnoWeb(turno, operador);
    }

    @GetMapping("/caixa/{turno}/resumo")
    public ResumoTurnoDto resumoTurno(Principal principal, @PathVariable Long turno) {
        return caixas.consultarTurnoWeb(turno, usuario(principal).getId());
    }

    @PostMapping("/caixa/{turno}/movimentacoes")
    public MovimentoCaixaDto movimentar(Principal principal, @PathVariable Long turno, @RequestBody MovimentoDto entrada) {
        return caixas.registrarMovimentacaoWeb(turno, entrada.chave(), entrada.tipo(),
                lerValorCaixa(entrada.valor()), entrada.observacao(), usuario(principal).getId());
    }

    @PostMapping("/caixa/{turno}/fechamento")
    public ResumoTurnoDto fechar(Principal principal, @PathVariable Long turno, @RequestBody FechamentoDto entrada) {
        return carrinho.fecharCaixa(usuario(principal).getId(), turno, entrada.chave(), entrada.versao(),
                lerValorCaixa(entrada.valorContado()));
    }

    private static BigDecimal lerValorCaixa(String valor) {
        if (valor == null || !valor.strip().matches("[0-9]{1,10}([.,][0-9]{1,2})?"))
            throw new IllegalArgumentException("Informe um valor monetário não negativo com até duas casas decimais.");
        return new BigDecimal(valor.strip().replace(',', '.'));
    }

    @GetMapping("/carrinho")
    public CarrinhoWeb.CarrinhoDto carrinho(Principal principal) {
        return carrinho.consultar(usuario(principal).getId());
    }

    @PostMapping("/carrinho/itens")
    public CarrinhoWeb.CarrinhoDto adicionar(Principal principal, @RequestBody AdicaoDto entrada) {
        return carrinho.adicionar(usuario(principal).getId(), entrada.caixaId(), entrada.versao(),
                entrada.produtoId(), entrada.quantidade(), entrada.entrada());
    }

    @DeleteMapping("/carrinho/itens/{numero}")
    public CarrinhoWeb.CarrinhoDto remover(Principal principal, @PathVariable int numero, @RequestParam Long versao) {
        return carrinho.remover(usuario(principal).getId(), versao, numero);
    }

    @DeleteMapping("/carrinho")
    public CarrinhoWeb.CarrinhoDto limpar(Principal principal, @RequestParam Long versao) {
        return carrinho.limpar(usuario(principal).getId(), versao);
    }

    @PostMapping("/vendas/finalizacao")
    public VendaConfirmada finalizar(Principal principal, @RequestBody PagamentoDto entrada) {
        Long operadorId = usuario(principal).getId();
        String recebido = entrada.valorPago();
        if (recebido == null || !recebido.strip().matches("[0-9]{1,8}([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException("Informe o valor recebido com até duas casas decimais.");
        }
        var dados = new FinalizacaoVenda(entrada.chave(), entrada.caixaId(), entrada.versao(),
                entrada.formaPagamento(), new BigDecimal(recebido.strip().replace(',', '.')),
                entrada.recebimentoConfirmado());
        return carrinho.finalizar(operadorId, dados);
    }

    @GetMapping("/vendas/finalizacao/{chave}")
    public VendaConfirmada consultarVenda(Principal principal, @PathVariable UUID chave) {
        return vendas.consultarConfirmacao(chave, usuario(principal).getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/vendas")
    public List<VendaHistoricoDto> historicoVendas(Principal principal,
            @RequestParam(required = false) Long vendaId,
            @RequestParam(required = false) LocalDate inicio,
            @RequestParam(required = false) LocalDate fim) {
        Usuario solicitante = usuario(principal);
        Long operadorId = "ADMIN".equalsIgnoreCase(solicitante.getPerfil()) ? null : solicitante.getId();
        return vendas.listarHistoricoWeb(vendaId, inicio, fim, operadorId);
    }

    @PostMapping("/vendas/{id}/cancelamento")
    public VendaHistoricoDto cancelarVenda(Principal principal, @PathVariable Long id,
            @RequestBody CancelamentoVendaDto entrada) {
        return vendas.cancelarVendaWeb(id, entrada.motivo(), usuario(principal).getId());
    }

    private Usuario usuario(Principal principal) {
        try {
            return usuarios.contaAtiva(principal == null ? null : principal.getName());
        } catch (UsernameNotFoundException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    public record MovimentoDto(UUID chave, String tipo, String valor, String observacao) {}
    public record FechamentoDto(UUID chave, String versao, String valorContado) {}
    public record AberturaDto(UUID chave, String valorInicial) {}
    public record AdicaoDto(Long caixaId, Long versao, Long produtoId, String quantidade, String entrada) {}
    public record PagamentoDto(UUID chave, Long caixaId, Long versao, String formaPagamento,
                              String valorPago, Boolean recebimentoConfirmado) {}
    public record CancelamentoVendaDto(String motivo) {}
    public record CaixaDto(Long id, String status, BigDecimal valorInicial, LocalDateTime dataAbertura,
                           Long operadorAberturaId, String operadorAberturaNome) {
        static CaixaDto de(Caixa c, String operadorAberturaNome) {
            return new CaixaDto(c.getId(), c.getStatus(), c.getValorInicial(), c.getDataAbertura(),
                    c.getOperadorAberturaId(), operadorAberturaNome);
        }
    }
}
