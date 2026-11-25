package br.com.nexo.system;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Ponto de entrada híbrido da aplicação Nexo (Spring Boot + JavaFX).
 */
@SpringBootApplication
public class SystemApplication extends Application {

	private ConfigurableApplicationContext springContext;

	public static void main(String[] args) {
		// Dispara o ciclo de vida do JavaFX (chama init() -> start())
		launch(args);
	}

	@Override
	public void init() {
		// Sobe o contexto do Spring Boot e conecta ao banco antes de abrir a interface
		springContext = new SpringApplicationBuilder(SystemApplication.class)
				.headless(false)
				.properties("spring.config.location=classpath:/application.properties")
				.run(getParameters().getRaw().toArray(new String[0]));
	}

	@Override
	public void start(Stage primaryStage) {
		// Tela inicial de validação da integração Spring + JavaFX
		Label statusLabel = new Label("Nexo PDV — Spring Boot + JavaFX rodando!");
		StackPane root = new StackPane(statusLabel);

		primaryStage.setTitle("Nexo System - Frente de Caixa");
		primaryStage.setScene(new Scene(root, 800, 600));
		primaryStage.show();
	}

	@Override
	public void stop() {
		// Encerra o Spring Boot e libera conexões ao fechar a janela
		if (springContext != null) {
			springContext.close();
		}
		Platform.exit();
	}
}