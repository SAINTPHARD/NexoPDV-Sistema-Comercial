package br.com.nexo.system;

import br.com.nexo.system.config.ConfiguracaoLocal;
import br.com.nexo.system.config.DadosConexaoLocal;
import br.com.nexo.system.service.ProvisionamentoUsuarios;
import br.com.nexo.system.ui.AssistenteConfiguracao;
import br.com.nexo.system.ui.AssistenteContas;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

/** Abre a interface antes do Spring: um terminal sem configuração pode escolher seu banco. */
@SpringBootApplication
public class SystemApplication extends Application {
    private static final Logger LOG = LoggerFactory.getLogger(SystemApplication.class);
    public static final String ACAO_CONFIGURAR = "nexo.configurarBanco";
    private volatile ConfigurableApplicationContext springContext;
    private volatile boolean encerrando;
    private ConfiguracaoLocal configuracao;
    private DadosConexaoLocal ultimoBanco = DadosConexaoLocal.padrao();

    public static void main(String[] args) {
        launch(args);
    }

    @Override public void start(Stage primaryStage) {
        var recursoIcone = getClass().getResource("/icons/NexoPDV.png");
        if (recursoIcone != null) {
            Image icone = new Image(recursoIcone.toExternalForm());
            if (!icone.isError()) primaryStage.getIcons().setAll(icone);
            else LOG.warn("Não foi possível carregar o ícone do Nexo PDV.");
        }
        // Automação e desenvolvimento continuam aceitando a configuração explícita existente.
        if (conexaoExterna(getParameters().getRaw())) {
            iniciarSpring(primaryStage, null, false);
            return;
        }
        configuracao = ConfiguracaoLocal.doUsuario();
        primaryStage.getProperties().put(ACAO_CONFIGURAR, (Runnable) () -> {
            encerrarContexto();
            mostrarConfiguracao(primaryStage, null);
        });
        try {
            var salva = configuracao.carregar();
            if (salva.isPresent()) {
                ultimoBanco = salva.get().dados();
                if (salva.get().temSenha()) {
                    String senha = configuracao.recuperarSenha(salva.get());
                    iniciarSpring(primaryStage, new AssistenteConfiguracao.Escolha(ultimoBanco, senha, true), false);
                    return;
                }
            }
            mostrarConfiguracao(primaryStage, null);
        } catch (IOException erro) {
            LOG.error("Não foi possível carregar a configuração local ou recuperar a senha protegida.", erro);
            mostrarConfiguracao(primaryStage, "A configuração ou senha salva não pôde ser recuperada. Confira os dados.");
        }
    }

    static boolean conexaoExterna(List<String> args) {
        if (args.contains("--configurar-banco")) return false;
        for (String nome : List.of("DB_URL", "DB_USERNAME", "DB_PASSWORD",
                "SPRING_DATASOURCE_URL", "SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD",
                "SPRING_APPLICATION_JSON", "SPRING_CONFIG_LOCATION")) {
            if (System.getenv(nome) != null || System.getProperty(nome) != null) return true;
        }
        if (List.of("spring.datasource.url", "spring.datasource.username", "spring.datasource.password",
                "spring.config.location").stream().anyMatch(p -> System.getProperty(p) != null)) return true;
        return args.stream().anyMatch(a -> a.startsWith("--spring.datasource.")
                || a.startsWith("--spring.config.location=") || a.startsWith("--DB_URL=")
                || a.startsWith("--DB_USERNAME=") || a.startsWith("--DB_PASSWORD="));
    }

    private void mostrarConfiguracao(Stage stage, String aviso) {
        AssistenteConfiguracao.mostrar(stage, ultimoBanco, configuracao.podeLembrarSenha(), aviso, escolha ->
                iniciarSpring(stage, escolha, true));
    }

    private void iniciarSpring(Stage stage, AssistenteConfiguracao.Escolha escolha, boolean salvar) {
        if (escolha != null) ultimoBanco = escolha.dados();
        AssistenteConfiguracao.aguardando(stage);
        Task<Void> tarefa = new Task<>() {
            @Override protected Void call() {
                var builder = new SpringApplicationBuilder(SystemApplication.class)
                        .headless(false)
                        .properties("spring.config.location=classpath:/application.properties");
                if (escolha != null) {
                    var dados = escolha.dados();
                    // Credenciais nunca são acrescentadas aos argumentos do processo.
                    // A origem é adicionada com precedência sobre os defaults do application.properties.
                    Map<String, Object> props = Map.of(
                            "spring.datasource.url", dados.url(),
                            "spring.datasource.username", dados.usuario(),
                            "spring.datasource.password", escolha.senha(),
                            "NEXO_ADMIN_INITIAL_PASSWORD", "",
                            "NEXO_OPERATOR_INITIAL_PASSWORD", "",
                            "nexo.backup.diretorio", ConfiguracaoLocal.diretorioDados()
                                    .resolve("backups").resolve(dados.banco() + "-" + UUID.nameUUIDFromBytes(
                                        dados.url().getBytes(StandardCharsets.UTF_8))).toString());
                    builder.initializers(ctx -> ctx.getEnvironment().getPropertySources()
                            .addFirst(new MapPropertySource("nexo-configuracao-local", props)));
                }
                var novoContexto = builder.run(getParameters().getRaw().toArray(new String[0]));
                synchronized (SystemApplication.this) {
                    if (encerrando) novoContexto.close();
                    else springContext = novoContexto;
                }
                return null;
            }
        };
        tarefa.setOnSucceeded(event -> Platform.runLater(() -> {
            if (encerrando || springContext == null) return;
            try {
                if (escolha != null) {
                    // O runner já migrou e protegeu contas legadas. O formulário só ativa pendentes.
                    var servico = springContext.getBean(ProvisionamentoUsuarios.class);
                    if (!AssistenteContas.mostrar(stage, servico, servico.listarPendentes())) {
                        encerrarContexto();
                        mostrarConfiguracao(stage, "Conclua a configuração das contas iniciais para continuar.");
                        return;
                    }
                    if (salvar) {
                        try {
                            configuracao.salvar(escolha.dados(), escolha.senha(), escolha.lembrar());
                        } catch (IOException erro) {
                            String mensagem = "A conexão funciona, mas não foi possível salvar a configuração. "
                                    + "A configuração anterior pode continuar em vigor; use Configurar conexão para tentar novamente.";
                            if (escolha.lembrar()) {
                                // Nunca recorre a senha em texto claro se a proteção nativa falhar.
                                try {
                                    configuracao.salvar(escolha.dados(), escolha.senha(), false);
                                    mensagem = "Dados de conexão salvos sem a senha. "
                                            + "A proteção do Windows não estava disponível; informe a senha na próxima execução.";
                                } catch (IOException ignorado) { /* mantém o aviso sobre a configuração anterior */ }
                            }
                            Alert aviso = new Alert(Alert.AlertType.WARNING, mensagem);
                            aviso.initOwner(stage);
                            aviso.showAndWait();
                        }
                    }
                }
                mostrarLogin(stage);
            } catch (Exception erro) {
                LOG.error("Falha após a inicialização do contexto Spring, ao validar contas ou abrir o login.", erro);
                encerrarContexto();
                falha(stage, escolha, "Não foi possível concluir a inicialização. Confira a configuração e as contas.");
            }
        }));
        tarefa.setOnFailed(event -> {
            LOG.error("Falha ao iniciar o contexto Spring.", tarefa.getException());
            falha(stage, escolha,
                    "Não foi possível iniciar o banco. Confira o PostgreSQL, a senha, as migrations e, se remoto, o certificado TLS.");
        });
        Thread worker = new Thread(tarefa, "nexo-inicializacao");
        worker.setDaemon(true);
        worker.start();
    }

    private void falha(Stage stage, AssistenteConfiguracao.Escolha escolha, String mensagem) {
        if (encerrando) return;
        if (escolha != null) mostrarConfiguracao(stage, mensagem);
        else {
            Alert alerta = new Alert(Alert.AlertType.ERROR, mensagem);
            alerta.initOwner(stage);
            alerta.setTitle("Nexo PDV - Falha de inicialização");
            alerta.showAndWait();
            Platform.exit();
        }
    }

    private void mostrarLogin(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
        loader.setControllerFactory(springContext::getBean);
        stage.setTitle("Nexo PDV - Acesso");
        stage.setScene(new Scene(loader.load()));
        stage.sizeToScene();
        stage.centerOnScreen();
        stage.show();
    }

    private synchronized void encerrarContexto() {
        if (springContext != null) {
            springContext.close();
            springContext = null;
        }
    }

    @Override public void stop() {
        encerrando = true;
        encerrarContexto();
    }
}
