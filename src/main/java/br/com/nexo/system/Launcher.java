package br.com.nexo.system;

import javafx.application.Application;

/**
 * Ponto de entrada do Nexo PDV: desktop por padrão ou web com --web.
 * Não estende javafx.application.Application para evitar falhas de module-path no Fat JAR do Spring Boot.
 */
public final class Launcher {

    // Impede instanciação direta desta classe de inicialização
    private Launcher() {
    }

    /**
     * Configura propriedades gráficas do JavaFX e inicia o ciclo de vida integrado ao Spring Boot.
     */
    public static void main(String[] args) {
        if (java.util.Arrays.asList(args).contains("--web")) {
            br.com.nexo.system.web.WebLauncher.run(java.util.Arrays.stream(args)
                    .filter(arg -> !arg.equals("--web")).toArray(String[]::new));
            return;
        }

        // Melhora a suavização e nitidez das fontes no Windows e em telas High-DPI
        System.setProperty("prism.lcdtext", "true");	
        System.setProperty("prism.subpixeltext", "true");

        // Encaminha os argumentos e sobe a aplicação JavaFX + contexto Spring
        Application.launch(SystemApplication.class, args);
    }
}
