package br.com.nexo.system.ui;

import java.io.IOException;

import org.springframework.stereotype.Component;

import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.service.AuthService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import br.com.nexo.system.SystemApplication;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

@Component
@org.springframework.context.annotation.Profile("!web")
@org.springframework.context.annotation.Scope("prototype")
public class LoginController {
    private final AuthService authService;
    private final JavaFxNavigationService navigationService;

    public LoginController(AuthService authService, JavaFxNavigationService navigationService) {
        this.authService = authService;
        this.navigationService = navigationService;
    }

    @FXML private TextField txtLogin;
    @FXML private PasswordField txtSenha;
    @FXML private Label lblErro;
    @FXML private Button btnConfigurarBanco;

    @FXML
    public void initialize() {
        Platform.runLater(() -> {
            if (txtLogin.getScene() != null && txtLogin.getScene().getWindow() != null) {
                boolean local = txtLogin.getScene().getWindow().getProperties()
                        .containsKey(SystemApplication.ACAO_CONFIGURAR);
                btnConfigurarBanco.setVisible(local);
                btnConfigurarBanco.setManaged(local);
            }
            txtLogin.requestFocus();
        });
    }

    @FXML
    private void configurarBanco() {
        var stage = (Stage) txtLogin.getScene().getWindow();
        Object acao = stage.getProperties().get(SystemApplication.ACAO_CONFIGURAR);
        if (acao instanceof Runnable configurar) {
            txtSenha.clear();
            configurar.run();
        }
    }

    /** Move o foco para a senha ao confirmar o login. */
    @FXML
    private void focarSenha() {
        txtSenha.requestFocus();
    }

    /** Valida as credenciais e abre o terminal de caixa. */
    @FXML
    private void entrar() {
        if (!authService.autenticar(txtLogin.getText(), txtSenha.getText())) {
            lblErro.setText("Usuário ou senha inválidos.");
            txtSenha.clear();
            txtSenha.requestFocus();
            return;
        }
        txtSenha.clear();
        Usuario usuario = authService.getUsuarioLogado();
        Stage stage = (Stage) txtLogin.getScene().getWindow();
        stage.setTitle("Nexo PDV - " + usuario.getNome());
        try {
            navigationService.mostrar(stage, "pdv.fxml", true);
        } catch (IOException erro) {
            authService.logout();
            lblErro.setText("Não foi possível abrir o terminal: " + erro.getMessage());
        }
    }
}
