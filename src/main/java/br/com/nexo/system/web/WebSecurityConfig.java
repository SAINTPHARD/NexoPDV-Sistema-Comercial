package br.com.nexo.system.web;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.rememberme.JdbcTokenRepositoryImpl;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import javax.sql.DataSource;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.HttpSessionMutexListener;

@Configuration
@EnableWebSecurity
@Profile("web")
public class WebSecurityConfig {

    /** Fornece um mutex estável para inicialização concorrente de beans com escopo de sessão. */
    @Bean
    ServletListenerRegistrationBean<HttpSessionMutexListener> mutexSessao() {
        return new ServletListenerRegistrationBean<>(new HttpSessionMutexListener());
    }

    @Bean
    PersistentTokenRepository persistentTokenRepository(ObjectProvider<DataSource> dataSources) {
        DataSource dataSource = dataSources.getIfAvailable();
        if (dataSource == null) return new org.springframework.security.web.authentication.rememberme.InMemoryTokenRepositoryImpl();
        JdbcTokenRepositoryImpl repository = new JdbcTokenRepositoryImpl();
        repository.setDataSource(dataSource);
        return repository;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of(
                "https://frontend-six-beige-51.vercel.app",
                "https://*.vercel.app",
                "http://localhost:5173"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    SecurityFilterChain nexoWebSecurity(HttpSecurity http, WebUsuarioDetailsService usuarios,
                                        PasswordEncoder encoder, PersistentTokenRepository tokenRepository) throws Exception {
        // Provedor de autenticação baseado no banco de dados (via WebUsuarioDetailsService + BCrypt/PasswordEncoder)
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(usuarios);
        provider.setPasswordEncoder(encoder);

        http.cors(Customizer.withDefaults())
                .authenticationProvider(provider)
                // Desabilita HTTP Basic para evitar o pop-up nativo do navegador ao retornar 401
                .httpBasic(AbstractHttpConfigurer::disable)
                // Mantém proteção CSRF baseada na sessão HTTP (o frontend obtém o token em GET /api/v1/csrf)
                .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
                // Regras de autorização por rota e perfil (ADMIN / OPERADOR)
                .authorizeHttpRequests(auth -> auth
                        // Libera despacho interno de erro do servlet
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Recursos públicos da SPA e endpoint inicial para obter o token CSRF
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/api/v1/csrf").permitAll()
                        // Endpoint de login via formulário (JSON/form-urlencoded)
                        .requestMatchers(HttpMethod.POST, "/api/v1/login", "/api/v1/usuarios/solicitacoes").permitAll()
                        // Leitura operacional permitida para ADMIN e OPERADOR
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/me",
                                "/api/v1/produtos",
                                "/api/v1/caixa",
                                "/api/v1/caixa/resumo",
                                "/api/v1/caixa/*/resumo",
                                "/api/v1/carrinho",
                                "/api/v1/vendas",
                                "/api/v1/vendas/finalizacao/*",
                                "/api/v1/relatorios/vendas-caixa").hasAnyRole("ADMIN", "OPERADOR")
                        // Operações de caixa, carrinho e finalização de venda permitidas para ADMIN e OPERADOR
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/caixa/abertura",
                                "/api/v1/caixa/*/movimentacoes",
                                "/api/v1/caixa/*/fechamento",
                                "/api/v1/carrinho/itens",
                                "/api/v1/vendas/finalizacao").hasAnyRole("ADMIN", "OPERADOR")
                        .requestMatchers(HttpMethod.POST, "/api/v1/vendas/*/cancelamento").hasRole("ADMIN")
                        // Gestão de usuários restrita a ADMIN
                        .requestMatchers(HttpMethod.GET, "/api/v1/usuarios").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/usuarios").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/usuarios/*/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/usuarios/*/aprovacao").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/usuarios/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/usuarios/*/redefinir-senha").hasRole("ADMIN")
                        // Gestão administrativa de produtos restrita a ADMIN
                        .requestMatchers(HttpMethod.POST, "/api/v1/produtos").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/produtos/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/produtos/*/estoque").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/produtos/*/status").hasRole("ADMIN")
                        // Limpeza e remoção de itens do carrinho permitidas para ADMIN e OPERADOR
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/carrinho", "/api/v1/carrinho/itens/*")
                                .hasAnyRole("ADMIN", "OPERADOR")
                        // Qualquer outra rota não mapeada é negada por padrão
                        .anyRequest().denyAll())
                // Autenticação via formulário tratada pela SPA React (sem redirecionamento HTML)
                .formLogin(form -> form
                        .loginPage("/")
                        .loginProcessingUrl("/api/v1/login")
                        .successHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .failureHandler((req, res, erro) -> {
                            // Garante ausência de WWW-Authenticate para o navegador não abrir diálogo nativo
                            res.setHeader("WWW-Authenticate", null);
                            ApiErrorResponse.write(res,
                                    HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized", "Credenciais inválidas.");
                        }))
                .rememberMe(remember -> remember
                        .key("nexo-web-remember-me-v1")
                        .tokenRepository(tokenRepository)
                        .userDetailsService(usuarios)
                        .tokenValiditySeconds(7 * 24 * 60 * 60)
                        .rememberMeParameter("remember-me")
                        .useSecureCookie(true)
                        .rememberMeCookieName("nexo-remember-me"))
                // Logout encerrando a sessão HTTP e removendo o cookie JSESSIONID
                .logout(logout -> logout
                        .logoutUrl("/api/v1/logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", "nexo-remember-me")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_NO_CONTENT)))
                // Evita salvar requisições de API na sessão para redirecionamento pós-login
                .requestCache(cache -> cache.disable())
                // Respostas de erro padronizadas em JSON (ApiErrorResponse)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req, res, erro) -> {
                            // Garante ausência de WWW-Authenticate em qualquer 401 da API
                            res.setHeader("WWW-Authenticate", null);
                            ApiErrorResponse.write(res,
                                    HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized", "Autenticação necessária.");
                        })
                        .accessDeniedHandler((req, res, erro) -> ApiErrorResponse.write(res,
                                HttpServletResponse.SC_FORBIDDEN, "Forbidden", "Acesso negado ou token CSRF inválido.")));

        return http.build();
    }
}
