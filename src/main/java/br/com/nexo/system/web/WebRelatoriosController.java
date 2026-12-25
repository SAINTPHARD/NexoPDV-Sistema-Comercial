package br.com.nexo.system.web;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.dto.RelatorioVendasCaixaDto;
import br.com.nexo.system.service.RelatorioWebService;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/relatorios")
@Profile("web")
public class WebRelatoriosController {
    private final WebUsuarioDetailsService usuarios;
    private final RelatorioWebService relatorios;

    public WebRelatoriosController(WebUsuarioDetailsService usuarios, RelatorioWebService relatorios) {
        this.usuarios = usuarios;
        this.relatorios = relatorios;
    }

    @GetMapping("/vendas-caixa")
    public RelatorioVendasCaixaDto vendasCaixa(Principal principal,
            @RequestParam(name = "inicio") LocalDate inicio,
            @RequestParam(name = "fim") LocalDate fim) {
        Usuario usuario;
        try {
            usuario = usuarios.contaAtiva(principal == null ? null : principal.getName());
        } catch (UsernameNotFoundException erro) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Long operadorId = "ADMIN".equalsIgnoreCase(usuario.getPerfil()) ? null : usuario.getId();
        return relatorios.gerar(inicio, fim, operadorId);
    }
}
