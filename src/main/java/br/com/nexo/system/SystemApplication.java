package br.com.nexo.system;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Ponto de entrada híbrido da aplicação Nexo (Spring Boot + JavaFX).
 */
@SpringBootApplication // Configura component scan, auto-configuração e contexto Spring.
public class SystemApplication extends Application {

	private static final Logger LOG = LoggerFactory.getLogger(SystemApplication.class);

	// Contexto usado para injetar repositórios e serviços nos controladores JavaFX.
	private ConfigurableApplicationContext springContext;

	// Inicia JavaFX; init() sobe Spring e start() monta a janela do PDV.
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
	public void start(Stage primaryStage) throws Exception {
		FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
		loader.setControllerFactory(springContext::getBean);
		Parent root = loader.load();
		// Login e PDV compartilham a mesma Stage, preservando o ícone na navegação.
		var recursoIcone = SystemApplication.class.getResource("/icons/NexoPDV.png");
		if (recursoIcone != null) {
			Image icone = new Image(recursoIcone.toExternalForm());
			if (!icone.isError()) {
				primaryStage.getIcons().setAll(icone);
			} else {
				LOG.warn("Não foi possível carregar o ícone do Nexo PDV.", icone.getException());
			}
		} else {
			LOG.warn("Ícone do Nexo PDV não encontrado nos recursos da aplicação.");
		}
		primaryStage.setTitle("Nexo PDV - Acesso");
		primaryStage.setScene(new Scene(root));
		primaryStage.centerOnScreen();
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
