package br.com.nexo.system.web;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.service.CaixaService;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDateTime;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Abertura persistida e carrinho temporário, sem endpoint de finalização de venda. */
@RestController
@RequestMapping("/api/v1")
@Profile("web")
public class WebOperacaoController {
    private final WebUsuarioDetailsService usuarios;
    private final CaixaService caixas;
    private final CarrinhoWeb carrinho;

    public WebOperacaoController(WebUsuarioDetailsService usuarios, CaixaService caixas, CarrinhoWeb carrinho) {
        this.usuarios = usuarios;
        this.caixas = caixas;
        this.carrinho = carrinho;
    }

    @GetMapping("/caixa")
    public CaixaDto caixa(Principal principal) {
        usuario(principal);
        return caixas.buscarCaixaAberto().map(CaixaDto::de)
                .orElseGet(() -> new CaixaDto(null, "FECHADO", null, null, null));
    }

    @PostMapping("/caixa/abertura")
    @ResponseStatus(HttpStatus.CREATED)
    public CaixaDto abrir(Principal principal, @RequestBody AberturaDto entrada) {
        Usuario operador = usuario(principal);
        String valor = entrada.valorInicial();
        if (valor == null || !valor.strip().matches("[0-9]{1,10}([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException("Informe um fundo inicial não negativo, com até duas casas decimais.");
        }
        return CaixaDto.de(caixas.abrirCaixa(new BigDecimal(valor.strip().replace(',', '.')), operador.getId()));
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

    private Usuario usuario(Principal principal) {
        try {
            return usuarios.contaAtiva(principal == null ? null : principal.getName());
        } catch (UsernameNotFoundException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErroDto invalido(IllegalArgumentException erro) {
        return new ErroDto(erro.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErroDto conflito(IllegalStateException erro) {
        return new ErroDto(erro.getMessage());
    }

    public record AberturaDto(String valorInicial) {}
    public record AdicaoDto(Long caixaId, Long versao, Long produtoId, String quantidade, String entrada) {}
    public record ErroDto(String message) {}
    public record CaixaDto(Long id, String status, BigDecimal valorInicial, LocalDateTime dataAbertura,
                           Long operadorAberturaId) {
        static CaixaDto de(Caixa c) {
            return new CaixaDto(c.getId(), c.getStatus(), c.getValorInicial(), c.getDataAbertura(), c.getOperadorAberturaId());
        }
    }
}
