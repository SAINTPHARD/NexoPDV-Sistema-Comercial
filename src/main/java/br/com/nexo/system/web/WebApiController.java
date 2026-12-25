package br.com.nexo.system.web;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Locale;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Primeira API versionada: identidade e catálogo, sem alterações comerciais. */
@RestController
@RequestMapping("/api/v1")
@Profile("web")
public class WebApiController {
    private final WebUsuarioDetailsService usuarios;
    private final ProdutoRepository produtos;

    public WebApiController(WebUsuarioDetailsService usuarios, ProdutoRepository produtos) {
        this.usuarios = usuarios;
        this.produtos = produtos;
    }

    @GetMapping("/csrf")
    public CsrfDto csrf(CsrfToken token) {
        return new CsrfDto(token.getHeaderName(), token.getToken());
    }

    @GetMapping("/me")
    public UsuarioDto me(Principal principal) {
        Usuario u = validarSessao(principal);
        return new UsuarioDto(u.getId(), u.getNome(), u.getLogin(), u.getPerfil());
    }

    @GetMapping("/produtos")
    public List<ProdutoDto> produtos(Principal principal,
                                     @RequestParam(name = "q", defaultValue = "") String q,
                                     @RequestParam(name = "status", defaultValue = "ATIVOS") String status) {
        Usuario usuario = validarSessao(principal);
        String filtro = usuario != null && "ADMIN".equalsIgnoreCase(usuario.getPerfil())
                ? status.strip().toUpperCase(Locale.ROOT) : "ATIVOS";
        if (!List.of("ATIVOS", "INATIVOS", "TODOS").contains(filtro)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filtro de status inv\u00e1lido.");
        }
        String busca = q.strip();
        if (busca.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Busca muito longa.");
        }
        // Prioriza um código de barras exato antes da busca parcial limitada a 50.
        if (!busca.isEmpty()) {
            var exato = switch (filtro) {
                case "INATIVOS" -> produtos.findByCodigoBarras(busca).filter(p -> !Boolean.TRUE.equals(p.getAtivo()));
                case "TODOS" -> produtos.findByCodigoBarras(busca);
                default -> produtos.findByCodigoBarrasAndAtivoTrue(busca);
            };
            if (exato.isPresent()) return List.of(ProdutoDto.de(exato.get()));
        }
        List<Produto> encontrados = switch (filtro) {
            case "INATIVOS" -> busca.isEmpty()
                    ? produtos.findTop100ByAtivoFalseOrderByDescricaoAsc()
                    : produtos.findTop100ByAtivoFalseAndDescricaoContainingIgnoreCaseOrAtivoFalseAndCodigoBarrasContainingOrderByDescricaoAsc(busca, busca);
            case "TODOS" -> busca.isEmpty()
                    ? produtos.findTop100ByOrderByDescricaoAsc()
                    : produtos.findTop100ByDescricaoContainingIgnoreCaseOrCodigoBarrasContainingOrderByDescricaoAsc(busca, busca);
            default -> busca.isEmpty()
                    ? produtos.findTop50ByAtivoTrueOrderByDescricaoAsc()
                    : produtos.findTop50ByAtivoTrueAndDescricaoContainingIgnoreCaseOrAtivoTrueAndCodigoBarrasContainingOrderByDescricaoAsc(busca, busca);
        };
        return encontrados.stream().map(ProdutoDto::de).toList();
    }

    public List<ProdutoDto> produtos(Principal principal, String q) {
        return produtos(principal, q, "ATIVOS");
    }

    private Usuario validarSessao(Principal principal) {
        try {
            return usuarios.contaAtiva(principal == null ? null : principal.getName());
        } catch (UsernameNotFoundException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }

    public record CsrfDto(String headerName, String token) {}
    public record UsuarioDto(Long id, String nome, String login, String perfil) {}
    public record ProdutoDto(Long id, String codigoBarras, String descricao,
                             BigDecimal precoVenda, BigDecimal estoqueAtual, boolean pesavel, boolean ativo) {
        static ProdutoDto de(Produto p) {
            return new ProdutoDto(p.getId(), p.getCodigoBarras(), p.getDescricao(), p.getPrecoVenda(),
                    p.getEstoqueAtual(), Boolean.TRUE.equals(p.getPesavel()), Boolean.TRUE.equals(p.getAtivo()));
        }
    }
}
