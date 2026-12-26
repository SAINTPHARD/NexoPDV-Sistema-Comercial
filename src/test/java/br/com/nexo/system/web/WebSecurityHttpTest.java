package br.com.nexo.system.web;

import br.com.nexo.system.config.SecurityConfig;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.UsuarioRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(WebSecurityHttpTest.Config.class)
@ActiveProfiles("web")
class WebSecurityHttpTest {
    @Configuration
    @EnableWebMvc
    @Import({WebSecurityConfig.class, SecurityConfig.class, WebUsuarioDetailsService.class, WebApiController.class})
    static class Config {
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean ProdutoRepository produtos() { return mock(ProdutoRepository.class); }
    }

    @Autowired WebApplicationContext contexto;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired PasswordEncoder encoder;
    MockMvc mvc;

    @BeforeEach void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        reset(usuarios, produtos);
        Usuario u = new Usuario();
        u.setId(1L);
        u.setLogin("caixa");
        u.setNome("Operador de teste");
        u.setPerfil("OPERADOR");
        u.definirSenha("senha-teste-http", encoder);
        when(usuarios.findByLoginIgnoreCaseAndAtivoTrue("caixa")).thenReturn(Optional.of(u));
        when(produtos.findTop50ByAtivoTrueOrderByDescricaoAsc()).thenReturn(List.of());
    }

    @Test void bloqueiaConsultaAnonimaELoginSemCsrf() throws Exception {
        mvc.perform(get("/api/v1/produtos"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").isNotEmpty());
        mvc.perform(post("/api/v1/login").param("username", "caixa").param("password", "senha-teste-http"))
                .andExpect(status().isForbidden());
    }

    @Test void csrfPublicoAceitaOriginVercelComCredenciais() throws Exception {
        mvc.perform(get("/api/v1/csrf").header("Origin", "https://preview-123.vercel.app"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://preview-123.vercel.app"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test void operadorNaoAcessaMutacoesAdministrativasPorChamadaDireta() throws Exception {
        MockHttpSession sessao = loginValido("caixa", "senha-teste-http");
        var csrf = mvc.perform(get("/api/v1/csrf").session(sessao)).andReturn();
        String header = JsonPath.read(csrf.getResponse().getContentAsString(), "$.headerName");
        String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");

        mvc.perform(post("/api/v1/vendas/41/cancelamento").session(sessao).header(header, token)
                        .contentType("application/json").content("{\"motivo\":\"teste\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/produtos/2/status").session(sessao).header(header, token)
                        .contentType("application/json").content("{\"ativo\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test void credenciaisInvalidasUsamErroJsonSemDesafioBasic() throws Exception {
        var csrf = mvc.perform(get("/api/v1/csrf")).andReturn();
        MockHttpSession sessao = (MockHttpSession) csrf.getRequest().getSession(false);
        String header = JsonPath.read(csrf.getResponse().getContentAsString(), "$.headerName");
        String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");

        mvc.perform(post("/api/v1/login").session(sessao).header(header, token)
                        .param("username", "caixa").param("password", "incorreta"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"))
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test void formularioAutenticaAdminEOperadorComAmesmaConfiguracao() throws Exception {
        Usuario admin = new Usuario();
        admin.setId(2L);
        admin.setLogin("admin");
        admin.setNome("Admin de teste");
        admin.setPerfil("ADMIN");
        admin.definirSenha("senha-admin-teste", encoder);
        when(usuarios.findByLoginIgnoreCaseAndAtivoTrue("admin")).thenReturn(Optional.of(admin));

        MockHttpSession operador = loginValido("caixa", "senha-teste-http");
        mvc.perform(get("/api/v1/me").session(operador))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("OPERADOR"));

        MockHttpSession sessaoAdmin = loginValido("admin", "senha-admin-teste");
        mvc.perform(get("/api/v1/me").session(sessaoAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("ADMIN"));
    }

    private MockHttpSession loginValido(String login, String senha) throws Exception {
        var csrf = mvc.perform(get("/api/v1/csrf")).andReturn();
        MockHttpSession sessao = (MockHttpSession) csrf.getRequest().getSession(false);
        String header = JsonPath.read(csrf.getResponse().getContentAsString(), "$.headerName");
        String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");
        var resultado = mvc.perform(post("/api/v1/login").session(sessao).header(header, token)
                        .param("username", login).param("password", senha))
                .andExpect(status().isNoContent()).andReturn();
        return (MockHttpSession) resultado.getRequest().getSession(false);
    }

    @Test void loginConsultaELogoutComTokenReal() throws Exception {
        var csrf = mvc.perform(get("/api/v1/csrf")).andExpect(status().isOk()).andReturn();
        MockHttpSession sessao = (MockHttpSession) csrf.getRequest().getSession(false);
        String header = JsonPath.read(csrf.getResponse().getContentAsString(), "$.headerName");
        String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");

        var login = mvc.perform(post("/api/v1/login").session(sessao).header(header, token)
                        .param("username", "caixa").param("password", "senha-teste-http"))
                .andExpect(status().isNoContent()).andReturn();
        MockHttpSession autenticada = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/api/v1/me").session(autenticada)).andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("caixa")).andExpect(jsonPath("$.senha").doesNotExist());
        mvc.perform(get("/api/v1/produtos").session(autenticada)).andExpect(status().isOk())
                .andExpect(content().json("[]"));

        var novoCsrf = mvc.perform(get("/api/v1/csrf").session(autenticada))
                .andExpect(status().isOk()).andReturn();
        String novoToken = JsonPath.read(novoCsrf.getResponse().getContentAsString(), "$.token");
        mvc.perform(post("/api/v1/logout").session(autenticada).header(header, novoToken))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/produtos")).andExpect(status().isUnauthorized());
    }
}
