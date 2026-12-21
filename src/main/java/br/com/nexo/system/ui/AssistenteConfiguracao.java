package br.com.nexo.system.ui;

import br.com.nexo.system.config.DadosConexaoLocal;
import java.sql.DriverManager;
import java.util.function.Consumer;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

/** Formulário independente do Spring: a primeira conexão é escolhida antes de migrar o banco. */
public final class AssistenteConfiguracao {
    public record Escolha(DadosConexaoLocal dados, String senha, boolean lembrar) {
        @Override public String toString() { return "Escolha[" + dados + "]"; }
    }

    private AssistenteConfiguracao() { }

    public static void mostrar(Stage stage, DadosConexaoLocal dados, boolean podeLembrar,
            String aviso, Consumer<Escolha> conectar) {
        TextField host = new TextField(dados.servidor());
        TextField porta = new TextField(String.valueOf(dados.porta()));
        TextField banco = new TextField(dados.banco());
        TextField usuario = new TextField(dados.usuario());
        PasswordField senha = new PasswordField();
        senha.setPromptText("Senha do PostgreSQL");
        CheckBox lembrar = new CheckBox("Lembrar senha neste usuário do Windows");
        lembrar.setDisable(!podeLembrar);
        lembrar.setStyle("-fx-text-fill: #e2e8f0;");

        VBox campos = new VBox(8, campo("Servidor", host), campo("Porta", porta),
                campo("Banco de dados (já criado)", banco), campo("Usuário PostgreSQL", usuario),
                campo("Senha do PostgreSQL", senha), lembrar);
        Label titulo = label("Configuração do Nexo PDV", "#f8fafc");
        titulo.setStyle("-fx-text-fill: #f8fafc; -fx-font-size: 23px; -fx-font-weight: bold;");
        Label instrucao = label("Use o banco PostgreSQL criado para este terminal. Em produção, prefira um usuário com privilégios restritos. Servidores remotos exigem TLS com certificado confiável.", "#cbd5e1");
        Label mensagem = label(aviso == null ? "" : aviso, "#fbbf24");
        mensagem.setMinHeight(50);
        Button testar = new Button("Testar conexão");
        Button continuar = new Button("Salvar e conectar");
        continuar.setDefaultButton(true);
        continuar.setStyle("-fx-background-color: #0284c7; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 10 16;");
        Button sair = new Button("Sair");
        sair.setOnAction(event -> stage.close());

        java.util.function.Supplier<Escolha> ler = () -> {
            int p;
            try { p = Integer.parseInt(porta.getText().trim()); }
            catch (NumberFormatException erro) { throw new IllegalArgumentException("Informe uma porta numérica."); }
            var config = new DadosConexaoLocal(host.getText(), p, banco.getText(), usuario.getText());
            if (senha.getText().isBlank()) throw new IllegalArgumentException("Informe a senha do PostgreSQL.");
            return new Escolha(config, senha.getText(), lembrar.isSelected());
        };
        testar.setOnAction(event -> {
            Escolha escolha;
            try { escolha = ler.get(); }
            catch (IllegalArgumentException erro) { mensagem.setText(erro.getMessage()); return; }
            campos.setDisable(true);
            testar.setDisable(true);
            continuar.setDisable(true);
            mensagem.setText("Testando acesso ao PostgreSQL...");
            Task<Void> teste = new Task<>() {
                @Override protected Void call() throws Exception {
                    Class.forName("org.postgresql.Driver");
                    try (var conexao = DriverManager.getConnection(escolha.dados().urlTeste(),
                            escolha.dados().usuario(), escolha.senha())) {
                        if (!conexao.isValid(5)) throw new java.sql.SQLException("Conexão inválida.");
                    }
                    return null;
                }
            };
            Runnable reativar = () -> {
                campos.setDisable(false);
                testar.setDisable(false);
                continuar.setDisable(false);
            };
            teste.setOnSucceeded(e -> {
                reativar.run();
                mensagem.setText("Conexão bem-sucedida. Nenhuma tabela foi alterada.");
            });
            teste.setOnFailed(e -> {
                reativar.run();
                mensagem.setText("Não foi possível conectar. Confira serviço, banco, usuário, senha e TLS.");
            });
            Thread worker = new Thread(teste, "nexo-testar-conexao");
            worker.setDaemon(true);
            worker.start();
        });
        continuar.setOnAction(event -> {
            try {
                Escolha escolha = ler.get();
                senha.clear();
                conectar.accept(escolha);
            } catch (IllegalArgumentException erro) {
                mensagem.setText(erro.getMessage());
            }
        });
        HBox acoes = new HBox(10, sair, testar, continuar);
        acoes.setAlignment(Pos.CENTER_RIGHT);
        VBox conteudo = new VBox(13, titulo, instrucao, campos, mensagem, acoes);
        conteudo.setPadding(new Insets(22));
        conteudo.setStyle("-fx-background-color: #0f172a; -fx-font-family: 'Segoe UI', Arial;");
        ScrollPane scroll = new ScrollPane(conteudo);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #0f172a; -fx-background-color: #0f172a;");
        stage.setMaximized(false);
        stage.setTitle("Nexo PDV - Configuração do banco");
        stage.setScene(new Scene(scroll, 570, 620));
        stage.sizeToScene();
        stage.centerOnScreen();
        stage.show();
    }

    public static void aguardando(Stage stage) {
        ProgressIndicator indicador = new ProgressIndicator();
        indicador.setMaxSize(45, 45);
        VBox box = new VBox(14, indicador, label("Conectando e preparando o banco de dados...", "#f8fafc"));
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(25));
        box.setStyle("-fx-background-color: #0f172a;");
        stage.setMaximized(false);
        stage.setTitle("Nexo PDV - Inicialização");
        stage.setScene(new Scene(box, 470, 190));
        stage.sizeToScene();
        stage.centerOnScreen();
        stage.show();
    }

    private static VBox campo(String nome, TextField entrada) {
        entrada.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8; -fx-padding: 8;");
        return new VBox(3, label(nome, "#e2e8f0"), entrada);
    }

    private static Label label(String texto, String cor) {
        Label label = new Label(texto);
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: " + cor + ";");
        return label;
    }
}
