package br.com.nexo.system.web;

import br.com.nexo.system.SystemApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** Inicializa o Spring sem iniciar o ciclo de vida do JavaFX. */
public final class WebLauncher {
    private WebLauncher() {}

    public static void run(String[] args) {
        new SpringApplicationBuilder(SystemApplication.class)
                .profiles("web")
                .web(WebApplicationType.SERVLET)
                .headless(true)
                .run(args);
    }
}
