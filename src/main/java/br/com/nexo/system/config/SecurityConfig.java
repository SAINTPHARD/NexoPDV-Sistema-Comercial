package br.com.nexo.system.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
/**
 * Classe de configuração de segurança do Spring Security.
 * @Configuration: Indica que esta classe contém definições de beans/configurações para o contexto do Spring.
 */
@Configuration // Declara métodos de configuração de beans Spring.
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
