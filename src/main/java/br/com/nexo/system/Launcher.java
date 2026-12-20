package br.com.nexo.system;

import javafx.application.Application;

/**
 * Ponto de entrada principal da aplicação desktop Nexo PDV.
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
        // Melhora a suavização e nitidez das fontes no Windows e em telas High-DPI
        System.setProperty("prism.lcdtext", "true");	
        System.setProperty("prism.subpixeltext", "true");

        // Encaminha os argumentos e sobe a aplicação JavaFX + contexto Spring
        Application.launch(SystemApplication.class, args);
    }
}