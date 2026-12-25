package br.com.nexo.system.ui;

import br.com.nexo.system.service.ProvisionamentoUsuarios;
import java.util.List;
import javafx.event.ActionEvent;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Provisiona apenas as contas iniciais realmente pendentes após as migrations. */
public final class AssistenteContas {
    private static final Logger LOG = LoggerFactory.getLogger(AssistenteContas.class);

    private AssistenteContas() { }

    public static boolean mostrar(Stage owner, ProvisionamentoUsuarios servico, List<String> pendentes) {
        if (pendentes.isEmpty()) return true;
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Nexo PDV - Contas iniciais");
        dialog.setHeaderText("Configure as contas pendentes");
        Label instrucao = new Label("Escolha senhas distintas, de pelo menos 12 caracteres (até 72 bytes). Contas já configuradas não serão alteradas.");
        instrucao.setWrapText(true);
        PasswordField admin = new PasswordField();
        PasswordField confirmarAdmin = new PasswordField();
        PasswordField operador = new PasswordField();
        PasswordField confirmarOperador = new PasswordField();
        VBox form = new VBox(9, instrucao);
        if (pendentes.contains("admin")) form.getChildren().addAll(new Label("Administrador (admin)"), admin,
                new Label("Confirmar senha do administrador"), confirmarAdmin);
        if (pendentes.contains("caixa")) form.getChildren().addAll(new Label("Operador (caixa)"), operador,
                new Label("Confirmar senha do operador"), confirmarOperador);
        Label mensagem = new Label();
        mensagem.setWrapText(true);
        mensagem.setStyle("-fx-text-fill: #b91c1c;");
        form.getChildren().add(mensagem);
        form.setPrefWidth(440);
        dialog.getDialogPane().setContent(form);
        ButtonType salvar = new ButtonType("Configurar contas", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(salvar, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(salvar).addEventFilter(ActionEvent.ACTION, e -> {
            if (!admin.getText().equals(confirmarAdmin.getText())
                    || !operador.getText().equals(confirmarOperador.getText())) {
                mensagem.setText("As confirmações de senha precisam coincidir.");
                e.consume();
                return;
            }
            try {
                servico.configurarPeloAssistente(admin.getText(), operador.getText());
            } catch (IllegalArgumentException erro) {
                mensagem.setText(erro.getMessage());
                e.consume();
            } catch (RuntimeException erro) {
                LOG.error("Falha ao configurar as contas iniciais pendentes.", erro);
                mensagem.setText("Não foi possível configurar as contas. Confira a conexão e tente novamente.");
                e.consume();
            }
        });
        try {
            return dialog.showAndWait().orElse(ButtonType.CANCEL) == salvar;
        } finally {
            admin.clear(); confirmarAdmin.clear(); operador.clear(); confirmarOperador.clear();
        }
    }
}
