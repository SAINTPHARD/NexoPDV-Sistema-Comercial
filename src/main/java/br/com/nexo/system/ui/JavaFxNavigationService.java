package br.com.nexo.system.ui;

import java.io.IOException;

import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** Carrega telas JavaFX com os controladores gerenciados pelo Spring. */
@Component
@org.springframework.context.annotation.Profile("!web")
public class JavaFxNavigationService {
    private final ApplicationContext applicationContext;

    public JavaFxNavigationService(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /** Troca o conteúdo da janela pela tela indicada. */
    public void mostrar(Stage stage, String recurso, boolean maximizada) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/" + recurso));
        loader.setControllerFactory(applicationContext::getBean);
        Parent root = loader.load();
        stage.setScene(new Scene(root));
        stage.setMaximized(maximizada);
        stage.centerOnScreen();
        stage.show();
    }
}
