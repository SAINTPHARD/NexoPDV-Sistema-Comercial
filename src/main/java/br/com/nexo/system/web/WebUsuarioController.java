package br.com.nexo.system.web;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.service.ProvisionamentoUsuarios;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/usuarios")
@Profile("web")
public class WebUsuarioController {
    private static final Pattern LOGIN = Pattern.compile("[A-Za-z0-9._-]{3,50}");
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final EntityManager entityManager;

    public WebUsuarioController(UsuarioRepository usuarios, PasswordEncoder encoder, EntityManager entityManager) {
        this.usuarios = usuarios; this.encoder = encoder; this.entityManager = entityManager;
    }

    public record UsuarioDto(Long id, String nome, String login, String perfil, String cargoFuncao, String contato, String observacaoSolicitacao, String status, boolean solicitacaoPendente) {}
    public record UsuarioRequest(String nome, String login, String senha, String perfil, String cargoFuncao, String contato, String observacaoSolicitacao, Boolean ativo) {}
    public record AprovacaoRequest(String perfil) {}
    public record StatusRequest(Boolean ativo) {}
    public record SenhaRequest(String senhaTemporaria) {}
    public record SolicitacaoResponse(String mensagem, boolean primeiroAdmin) {}

    @GetMapping
    public List<UsuarioDto> listar() { return usuarios.findAllByOrderByNomeAsc().stream().map(this::dto).toList(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UsuarioDto criar(@RequestBody UsuarioRequest req) {
        validarDados(req, true);
        String login = req.login().strip();
        if (usuarios.existsByLoginIgnoreCase(login)) throw conflitoLogin();
        Usuario novo = montarUsuario(req, login);
        novo.setPerfil(req.perfil().toUpperCase(Locale.ROOT));
        novo.setAtivo(req.ativo() == null || req.ativo());
        novo.setSolicitacaoPendente(false);
        return dto(usuarios.save(novo));
    }

    @PatchMapping("/{id}/status")
    @Transactional
    public UsuarioDto status(@PathVariable Long id, @RequestBody StatusRequest req, org.springframework.security.core.Authentication auth) {
        if (req.ativo() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o status.");
        Usuario usuario = buscar(id);
        Usuario atual = usuarios.findByLoginIgnoreCase(auth.getName()).orElseThrow();
        if (!req.ativo() && atual.getId().equals(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Não é possível inativar o próprio usuário.");
        if (!req.ativo() && "ADMIN".equals(usuario.getPerfil()) && Boolean.TRUE.equals(usuario.getAtivo())
                && usuarios.countByPerfilIgnoreCaseAndAtivoTrue("ADMIN") <= 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mantenha ao menos um administrador ativo.");
        usuario.setAtivo(req.ativo());
        return dto(usuarios.save(usuario));
    }

    @PostMapping("/{id}/redefinir-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void redefinirSenha(@PathVariable Long id, @RequestBody SenhaRequest req) {
        if (req == null || !ProvisionamentoUsuarios.senhaForte(req.senhaTemporaria())) throw senhaInvalida();
        Usuario usuario = buscar(id); usuario.definirSenha(req.senhaTemporaria(), encoder); usuarios.save(usuario);
    }

    @PatchMapping("/{id}/aprovacao")
    @Transactional
    public UsuarioDto aprovar(@PathVariable Long id, @RequestBody AprovacaoRequest req) {
        if (req == null || !perfilValido(req.perfil())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Perfil inválido.");
        Usuario usuario = buscar(id);
        if (!usuario.isSolicitacaoPendente()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta conta não está pendente de aprovação.");
        usuario.setPerfil(req.perfil().toUpperCase(Locale.ROOT)); usuario.setAtivo(true); usuario.setSolicitacaoPendente(false);
        return dto(usuarios.save(usuario));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void recusar(@PathVariable Long id) {
        Usuario usuario = buscar(id);
        if (!usuario.isSolicitacaoPendente() || Boolean.TRUE.equals(usuario.getAtivo()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Somente solicitações pendentes podem ser recusadas.");
        if (usuarios.possuiMovimentacoes(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta conta possui vendas ou movimentações vinculadas.");
        usuarios.delete(usuario);
    }

    @PostMapping("/solicitacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public SolicitacaoResponse solicitarConta(@RequestBody UsuarioRequest req) {
        validarDados(req, false);
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(73910426)").getSingleResult();
        String login = req.login().strip();
        if (usuarios.existsByLoginIgnoreCase(login)) throw conflitoLogin();
        boolean primeiroAdmin = !usuarios.existsByPerfilIgnoreCase("ADMIN");
        Usuario novo = montarUsuario(req, login);
        novo.setPerfil(primeiroAdmin ? "ADMIN" : "OPERADOR"); novo.setAtivo(primeiroAdmin);
        novo.setSolicitacaoPendente(!primeiroAdmin);
        usuarios.save(novo);
        return new SolicitacaoResponse(primeiroAdmin ? "Conta de administrador criada. Entre com suas credenciais." : "Solicitação encaminhada para aprovação do gerente.", primeiroAdmin);
    }

    private Usuario montarUsuario(UsuarioRequest req, String login) {
        Usuario u = new Usuario(); u.setNome(req.nome().strip()); u.setLogin(login);
        u.setCargoFuncao(opcional(req.cargoFuncao(), 120)); u.setContato(opcional(req.contato(), 160));
        u.setObservacaoSolicitacao(opcional(req.observacaoSolicitacao(), 500)); u.definirSenha(req.senha(), encoder); return u;
    }
    private void validarDados(UsuarioRequest req, boolean perfilObrigatorio) {
        if (req == null || req.nome() == null || req.nome().isBlank() || req.nome().strip().length() > 120
                || req.login() == null || !LOGIN.matcher(req.login()).matches()
                || !ProvisionamentoUsuarios.senhaForte(req.senha())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe nome, login sem espaços e senha forte com pelo menos 12 caracteres.");
        if (perfilObrigatorio && !perfilValido(req.perfil())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Perfil inválido.");
        if (req.cargoFuncao() != null && req.cargoFuncao().length() > 120 || req.contato() != null && req.contato().length() > 160 || req.observacaoSolicitacao() != null && req.observacaoSolicitacao().length() > 500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Um dos campos opcionais excede o tamanho permitido.");
    }
    private boolean perfilValido(String perfil) { return perfil != null && (perfil.equalsIgnoreCase("ADMIN") || perfil.equalsIgnoreCase("OPERADOR")); }
    private String opcional(String valor, int max) { if (valor == null || valor.isBlank()) return null; String v = valor.strip(); if (v.length() > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Campo opcional excede o tamanho permitido."); return v; }
    private ResponseStatusException conflitoLogin() { return new ResponseStatusException(HttpStatus.CONFLICT, "Este login já está cadastrado."); }
    private ResponseStatusException senhaInvalida() { return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use uma senha exclusiva com pelo menos 12 caracteres e no máximo 72 bytes."); }
    private Usuario buscar(Long id) { return usuarios.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado.")); }
    private UsuarioDto dto(Usuario u) { return new UsuarioDto(u.getId(), u.getNome(), u.getLogin(), u.getPerfil(), u.getCargoFuncao(), u.getContato(), u.getObservacaoSolicitacao(), Boolean.TRUE.equals(u.getAtivo()) ? "ATIVO" : "INATIVO", u.isSolicitacaoPendente()); }
}
