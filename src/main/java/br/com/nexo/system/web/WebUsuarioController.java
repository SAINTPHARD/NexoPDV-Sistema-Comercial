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
import org.springframework.security.core.Authentication;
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
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.entityManager = entityManager;
    }

    public record UsuarioDto(Long id, String nome, String login, String perfil, String status) {}
    public record UsuarioRequest(String nome, String login, String senha, String perfil) {}
    public record StatusRequest(Boolean ativo) {}
    public record SenhaRequest(String senhaTemporaria) {}
    public record SolicitacaoResponse(String mensagem, boolean primeiroAdmin) {}

    @GetMapping
    public List<UsuarioDto> listar() {
        return usuarios.findAllByOrderByNomeAsc().stream().map(this::dto).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UsuarioDto criar(@RequestBody UsuarioRequest req) {
        validarDados(req, true);
        String login = req.login().strip();
        if (usuarios.existsByLoginIgnoreCase(login)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Este login já está cadastrado.");
        Usuario novo = new Usuario();
        novo.setNome(req.nome().strip()); novo.setLogin(login);
        novo.setPerfil(req.perfil().toUpperCase(Locale.ROOT)); novo.setAtivo(true);
        novo.definirSenha(req.senha(), encoder);
        return dto(usuarios.save(novo));
    }

    @PatchMapping("/{id}/status")
    @Transactional
    public UsuarioDto status(@PathVariable Long id, @RequestBody StatusRequest req, Authentication auth) {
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
        if (!ProvisionamentoUsuarios.senhaForte(req.senhaTemporaria())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use uma senha exclusiva com pelo menos 12 caracteres e no máximo 72 bytes.");
        Usuario usuario = buscar(id);
        usuario.definirSenha(req.senhaTemporaria(), encoder);
        usuarios.save(usuario);
    }

    @PostMapping("/solicitacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public SolicitacaoResponse solicitarConta(@RequestBody UsuarioRequest req) {
        validarDados(req, false);
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(73910426)").getSingleResult();
        String login = req.login().strip();
        if (usuarios.existsByLoginIgnoreCase(login)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Este login já está cadastrado.");
        boolean primeiroAdmin = !usuarios.existsByPerfilIgnoreCase("ADMIN");
        Usuario novo = new Usuario();
        novo.setNome(req.nome().strip()); novo.setLogin(login);
        novo.setPerfil(primeiroAdmin ? "ADMIN" : "OPERADOR"); novo.setAtivo(primeiroAdmin);
        novo.definirSenha(req.senha(), encoder);
        usuarios.save(novo);
        return new SolicitacaoResponse(primeiroAdmin ? "Conta de administrador criada. Entre com suas credenciais." : "Solicitação registrada e aguardando ativação de um administrador.", primeiroAdmin);
    }

    private void validarDados(UsuarioRequest req, boolean perfilObrigatorio) {
        if (req == null || req.nome() == null || req.nome().isBlank() || req.nome().strip().length() > 120
                || req.login() == null || !LOGIN.matcher(req.login().strip()).matches()
                || !ProvisionamentoUsuarios.senhaForte(req.senha()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe nome, login válido e senha forte (12 a 72 bytes).");
        if (perfilObrigatorio && (req.perfil() == null || !(req.perfil().equalsIgnoreCase("ADMIN") || req.perfil().equalsIgnoreCase("OPERADOR"))))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Perfil inválido.");
    }
    private Usuario buscar(Long id) { return usuarios.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado.")); }
    private UsuarioDto dto(Usuario u) { return new UsuarioDto(u.getId(), u.getNome(), u.getLogin(), u.getPerfil(), Boolean.TRUE.equals(u.getAtivo()) ? "ATIVO" : "INATIVO"); }
}
