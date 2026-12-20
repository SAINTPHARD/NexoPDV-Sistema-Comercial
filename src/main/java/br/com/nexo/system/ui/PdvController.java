package br.com.nexo.system.ui;

import java.awt.Desktop;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.ItemVenda;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.domain.FormaPagamento;
import br.com.nexo.system.dto.ItemCupomRow;
import br.com.nexo.system.domain.MovimentacaoCaixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.CupomNaoFiscalService;
import br.com.nexo.system.service.AuthService;
import br.com.nexo.system.service.BackupService;
import br.com.nexo.system.service.RelatorioService;
import br.com.nexo.system.service.RelatorioService.DashboardResumo;
import br.com.nexo.system.service.RelatorioService.ResumoPagamentoRow;
import br.com.nexo.system.service.RelatorioService.RankingProdutoRow;
import br.com.nexo.system.ui.JavaFxNavigationService;
import br.com.nexo.system.service.ProdutoService;
import br.com.nexo.system.service.VendaService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TableRow;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Controlador principal da Frente de Caixa (PDV).
 * Gerenciado pelo Spring (@Component) para permitir injeção de repositórios e serviços.
 */
@Component
public class PdvController {

    private final ProdutoRepository produtoRepository;
    private final ProdutoService produtoService;
    private final VendaRepository vendaRepository;
    private final VendaService vendaService;
    private final CupomNaoFiscalService cupomNaoFiscalService;
    private final CaixaService caixaService;
    private final AuthService authService;
    private final BackupService backupService;
    private final JavaFxNavigationService navigationService;
    private final RelatorioService relatorioService;

    public PdvController(ProdutoRepository produtoRepository,
                         ProdutoService produtoService,
                         VendaRepository vendaRepository,
                         VendaService vendaService,
                         CupomNaoFiscalService cupomNaoFiscalService,
                         CaixaService caixaService,
                         AuthService authService,
                         BackupService backupService,
                         JavaFxNavigationService navigationService,
                         RelatorioService relatorioService) {
        this.produtoRepository = produtoRepository;
        this.produtoService = produtoService;
        this.vendaRepository = vendaRepository;
        this.vendaService = vendaService;
        this.cupomNaoFiscalService = cupomNaoFiscalService;
        this.caixaService = caixaService;
        this.authService = authService;
        this.backupService = backupService;
        this.navigationService = navigationService;
        this.relatorioService = relatorioService;
    }

    @FXML private BorderPane rootPane;
    @FXML private Label lblStatusCaixa;
    @FXML private Label lblOperador;
    @FXML private Label lblDataHora;
    @FXML private TextField txtCodigoBarras;
    @FXML private Label lblMensagemErro;
    @FXML private Label lblCpfCliente;

    @FXML private Label lblUltimoProduto;
    @FXML private Label lblUltimaQtd;
    @FXML private Label lblUltimoUnitario;
    @FXML private Label lblUltimoTotal;
    @FXML private Label lblTotalItens;
    @FXML private Label lblSubtotalGeral;

    @FXML private TableView<ItemCupomRow> tabelaItens;
    @FXML private TableColumn<ItemCupomRow, String> colNumero;
    @FXML private TableColumn<ItemCupomRow, String> colCodigo;
    @FXML private TableColumn<ItemCupomRow, String> colDescricao;
    @FXML private TableColumn<ItemCupomRow, String> colQtd;
    @FXML private TableColumn<ItemCupomRow, String> colUnitario;
    @FXML private TableColumn<ItemCupomRow, String> colSubtotal;

    private final ObservableList<ItemCupomRow> itensCupom = FXCollections.observableArrayList();

    private final NumberFormat moedaFormat = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));

    private String cpfClienteAtual;

    /**
     * Executado automaticamente pelo JavaFX logo após carregar o arquivo FXML.
     */
    @FXML
    public void initialize() {
        configurarTabela();
        iniciarRelogio();
        configurarAtalhosTeclado();
        atualizarOperadorLogado();
        atualizarStatusCaixa();

        Platform.runLater(() -> txtCodigoBarras.requestFocus());
    }

    /**
     * Vincula cada coluna da TableView aos campos do record ItemCupomRow.
     */
    private void configurarTabela() {
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().numero())));
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().codigo()));
        colDescricao.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().descricao()));
        colQtd.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().qtdFormatada()));
        colUnitario.setCellValueFactory(c -> new SimpleStringProperty(moedaFormat.format(c.getValue().unitario())));
        colSubtotal.setCellValueFactory(c -> new SimpleStringProperty(moedaFormat.format(c.getValue().subtotal())));
        tabelaItens.setPlaceholder(new Label("Não há conteúdo na tabela"));
        tabelaItens.setItems(itensCupom);
    }

    /**
     * Atualiza o relógio no cabeçalho da tela a cada 1 segundo.
     */
    private void atualizarOperadorLogado() {
        Usuario usuario = authService.getUsuarioLogado();
        if (usuario != null) {
            lblOperador.setText("Operador: " + usuario.getNome() + " (" + usuario.getPerfil() + ") | Terminal: 01");
        }
    }

    private boolean autorizarSupervisor() {
        PasswordField senha = new PasswordField();
        senha.setPromptText("Senha do Administrador");
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Autorização do Administrador");
        dialog.setHeaderText("Esta operação exige autorização de um administrador.");
        dialog.initOwner(rootPane.getScene().getWindow());
        dialog.getDialogPane().setContent(new VBox(10, new Label("Senha do Administrador:"), senha));
        ButtonType autorizar = new ButtonType("Autorizar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(autorizar, ButtonType.CANCEL);
        aplicarTemaEscuro(dialog);
        dialog.setOnShown(event -> senha.requestFocus());
        Optional<ButtonType> resultado = dialog.showAndWait();
        if (resultado.isPresent() && resultado.get() == autorizar
                && authService.autorizarSupervisor(senha.getText())) {
            return true;
        }
        Alert negado = new Alert(Alert.AlertType.ERROR);
        negado.setTitle("Acesso negado");
        negado.setHeaderText("A operação não foi autorizada");
        negado.setContentText("A senha informada não pertence a um administrador ativo.");
        aplicarTemaEscuro(negado);
        negado.showAndWait();
        return false;
    }

    /** Gera o backup após validar ADMIN ou autorização de supervisor. */
    private void gerarBackupComAutorizacao() {
        if (!authService.isAdmin() && !autorizarSupervisor()) return;
        executarBackupBanco();
    }

    private void executarBackupBanco() {
        try {
            Path arquivo = backupService.gerarBackupBanco();
            Alert sucesso = new Alert(Alert.AlertType.INFORMATION);
            sucesso.setTitle("Backup concluído");
            sucesso.setHeaderText("Backup do banco salvo com sucesso");
            sucesso.setContentText(arquivo.toString());
            sucesso.initOwner(rootPane.getScene().getWindow());
            aplicarTemaEscuro(sucesso);
            sucesso.showAndWait();
        } catch (IOException | RuntimeException erro) {
            mostrarErro("Não foi possível gerar o backup: " + erro.getMessage());
        }
    }

    private void trocarOperador() {
        Stage stage = (Stage) rootPane.getScene().getWindow();
        authService.logout();
        try {
            navigationService.mostrar(stage, "login.fxml", false);
            stage.setTitle("Nexo PDV - Acesso");
        } catch (IOException erro) {
            mostrarErro("Não foi possível voltar à tela de login: " + erro.getMessage());
        }
    }

    private void iniciarRelogio() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        Timeline clock = new Timeline(new KeyFrame(Duration.ZERO, e ->
                lblDataHora.setText(LocalDateTime.now().format(fmt))
        ), new KeyFrame(Duration.seconds(1)));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();
    }

    /**
     * Captura teclas de função em qualquer lugar da tela para operação sem mouse.
     */
    private void configurarAtalhosTeclado() {
        rootPane.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isControlDown() && event.getCode() == KeyCode.L) {
                event.consume();
                trocarOperador();
            } else if (event.getCode() == KeyCode.F2) {
                abrirBuscaProdutos();
                event.consume();
            } else if (event.getCode() == KeyCode.F5) {
                abrirTelaPagamento();
                event.consume();
            } else if (event.getCode() == KeyCode.F6) {
                informarCpfCliente();
                event.consume();
            } else if (event.getCode() == KeyCode.F7) {
                event.consume();
                abrirGestaoProdutos();
            } else if (event.getCode() == KeyCode.F4) {
                cancelarUltimoItem();
                event.consume();
            } else if (event.getCode() == KeyCode.F8) {
                limparVenda();
                event.consume();
            } else if (event.getCode() == KeyCode.F12) {
                event.consume();
                abrirHistoricoVendas();
            } else if (event.getCode() == KeyCode.F10) {
                event.consume();
                abrirMenuCaixa();
            } else if (event.getCode() == KeyCode.F11) {
                event.consume();
                abrirDashboardGerencial();
            }
        });
    }

    /** Abre a busca modal e adiciona o produto confirmado ao cupom. */
    private void abrirBuscaProdutos() {
        if (!exigirCaixaAberto()) return;
        Dialog<Produto> dialog = new Dialog<>();
        dialog.setTitle("Buscar produto");
        dialog.setHeaderText("Selecione um produto para adicionar ao cupom");
        dialog.initOwner(rootPane.getScene().getWindow());
        TextField campoBusca = new TextField();
        campoBusca.setPromptText("Digite o nome ou código do produto...");
        campoBusca.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8; -fx-border-color: #475569;");
        ObservableList<Produto> produtos = FXCollections.observableArrayList();
        TableView<Produto> tabela = new TableView<>(produtos);
        TableColumn<Produto, String> colunaCodigo = new TableColumn<>("Código");
        colunaCodigo.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getCodigoBarras() == null ? "" : celula.getValue().getCodigoBarras()));
        colunaCodigo.setPrefWidth(150);
        TableColumn<Produto, String> colunaDescricao = new TableColumn<>("Descrição");
        colunaDescricao.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getDescricao()));
        colunaDescricao.setPrefWidth(310);
        TableColumn<Produto, String> colunaPreco = new TableColumn<>("Preço Unitário");
        colunaPreco.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getPrecoVenda())));
        colunaPreco.setPrefWidth(145);
        NumberFormat estoqueFormat = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
        estoqueFormat.setMinimumFractionDigits(3);
        estoqueFormat.setMaximumFractionDigits(3);
        TableColumn<Produto, String> colunaEstoque = new TableColumn<>("Estoque Atual");
        colunaEstoque.setCellValueFactory(celula -> new SimpleStringProperty(estoqueFormat.format(celula.getValue().getEstoqueAtual())));
        colunaEstoque.setPrefWidth(140);
        tabela.getColumns().addAll(colunaCodigo, colunaDescricao, colunaPreco, colunaEstoque);
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabela.setPlaceholder(new Label("Nenhum produto encontrado"));
        tabela.setPrefHeight(360);
        tabela.setStyle("-fx-control-inner-background: #0f172a; -fx-background-color: #0f172a; -fx-text-background-color: #f8fafc; -fx-table-cell-border-color: #334155;");
        VBox conteudo = new VBox(10, campoBusca, tabela);
        conteudo.setPadding(new javafx.geometry.Insets(12));
        conteudo.setStyle("-fx-background-color: #0f172a;");
        dialog.getDialogPane().setContent(conteudo);
        dialog.getDialogPane().setStyle("-fx-background-color: #0f172a; -fx-text-fill: #f8fafc;");
        dialog.getDialogPane().getStylesheets().addAll(rootPane.getScene().getStylesheets());
        ButtonType btnAdicionar = new ButtonType("Adicionar item", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(btnAdicionar, ButtonType.CANCEL);
        Button botaoAdicionar = (Button) dialog.getDialogPane().lookupButton(btnAdicionar);
        botaoAdicionar.setDisable(true);
        tabela.getSelectionModel().selectedItemProperty().addListener((observavel, anterior, atual) -> botaoAdicionar.setDisable(atual == null));
        dialog.setResultConverter(botao -> botao == btnAdicionar ? tabela.getSelectionModel().getSelectedItem() : null);
        campoBusca.textProperty().addListener((observavel, anterior, termo) -> atualizarResultadosBusca(termo, produtos, tabela));
        campoBusca.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DOWN) {
                if (!produtos.isEmpty() && tabela.getSelectionModel().getSelectedItem() == null) {
                    tabela.getSelectionModel().selectFirst();
                }
                tabela.requestFocus();
                event.consume();
            } else if (event.getCode() == KeyCode.ENTER) {
                if (!produtos.isEmpty() && tabela.getSelectionModel().getSelectedItem() == null) {
                    tabela.getSelectionModel().selectFirst();
                }
                if (tabela.getSelectionModel().getSelectedItem() != null) {
                    botaoAdicionar.fire();
                }
                event.consume();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                dialog.setResult(null);
                dialog.close();
                event.consume();
            }
        });
        tabela.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                if (!produtos.isEmpty() && tabela.getSelectionModel().getSelectedItem() == null) {
                    tabela.getSelectionModel().selectFirst();
                }
                if (tabela.getSelectionModel().getSelectedItem() != null) {
                    botaoAdicionar.fire();
                }
                event.consume();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                dialog.setResult(null);
                dialog.close();
                event.consume();
            }
        });
        tabela.setRowFactory(grade -> {
            TableRow<Produto> linha = new TableRow<>();
            linha.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !linha.isEmpty()) {
                    tabela.getSelectionModel().select(linha.getItem());
                    botaoAdicionar.fire();
                }
            });
            return linha;
        });
        atualizarResultadosBusca("", produtos, tabela);
        dialog.setOnShown(evento -> Platform.runLater(campoBusca::requestFocus));
        Produto produtoSelecionado = dialog.showAndWait().orElse(null);
        if (produtoSelecionado != null) {
            registrarItem(produtoSelecionado, BigDecimal.ONE);
        }
        txtCodigoBarras.requestFocus();
    }

    /** Consulta produtos ativos e seleciona o primeiro resultado. */
    private void atualizarResultadosBusca(String termo, ObservableList<Produto> produtos, TableView<Produto> tabela) {
        String filtro = termo == null ? "" : termo.trim();
        List<Produto> encontrados = filtro.isEmpty() ? produtoRepository.findTop50ByAtivoTrueOrderByDescricaoAsc() : produtoRepository.findTop50ByAtivoTrueAndDescricaoContainingIgnoreCaseOrAtivoTrueAndCodigoBarrasContainingOrderByDescricaoAsc(filtro, filtro);
        produtos.setAll(encontrados);
        if (!encontrados.isEmpty()) {
            tabela.getSelectionModel().selectFirst();
        } else {
            tabela.getSelectionModel().clearSelection();
        }
    }

    /** Abre o cadastro, a edição e a reposição rápida de produtos. */
    private void abrirGestaoProdutos() {
        if (!authService.isAdmin() && !autorizarSupervisor()) return;
        ObservableList<Produto> produtos = FXCollections.observableArrayList();
        TextField filtro = new TextField();
        filtro.setPromptText("Filtrar por código ou descrição...");
        filtro.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8;");
        TableView<Produto> tabela = new TableView<>(produtos);
        TableColumn<Produto, String> colunaCodigo = new TableColumn<>("Código");
        colunaCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCodigoBarras() == null ? "" : c.getValue().getCodigoBarras()));
        TableColumn<Produto, String> colunaDescricao = new TableColumn<>("Descrição");
        colunaDescricao.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDescricao()));
        TableColumn<Produto, String> colunaPreco = new TableColumn<>("Preço");
        colunaPreco.setCellValueFactory(c -> new SimpleStringProperty(moedaFormat.format(c.getValue().getPrecoVenda())));
        TableColumn<Produto, String> colunaEstoque = new TableColumn<>("Estoque");
        colunaEstoque.setCellValueFactory(c -> new SimpleStringProperty(String.format(Locale.of("pt", "BR"), "%.3f", c.getValue().getEstoqueAtual())));
        TableColumn<Produto, String> colunaStatus = new TableColumn<>("Status");
        colunaStatus.setCellValueFactory(c -> new SimpleStringProperty(Boolean.TRUE.equals(c.getValue().getAtivo()) ? "Ativo" : "Inativo"));
        tabela.getColumns().addAll(colunaCodigo, colunaDescricao, colunaPreco, colunaEstoque, colunaStatus);
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabela.setPlaceholder(new Label("Nenhum produto encontrado"));
        tabela.setPrefHeight(300);
        tabela.setStyle("-fx-control-inner-background: #0f172a; -fx-background-color: #0f172a; -fx-text-background-color: #f8fafc; -fx-table-cell-border-color: #334155;");
        TextField campoCodigo = new TextField();
        campoCodigo.setPromptText("Código de Barras");
        campoCodigo.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8;");
        TextField campoDescricao = new TextField();
        campoDescricao.setPromptText("Descrição");
        campoDescricao.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8;");
        TextField campoPreco = new TextField();
        campoPreco.setPromptText("Preço de Venda (R$)");
        campoPreco.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8;");
        TextField campoEstoque = new TextField("0,000");
        campoEstoque.setPromptText("Estoque Atual");
        campoEstoque.setStyle("-fx-control-inner-background: #1e293b; -fx-text-fill: #f8fafc; -fx-prompt-text-fill: #94a3b8;");
        CheckBox ativo = new CheckBox("Ativo");
        ativo.setSelected(true);
        ativo.setStyle("-fx-text-fill: #f8fafc;");
        GridPane formulario = new GridPane();
        formulario.setHgap(10);
        formulario.setVgap(8);
        formulario.add(new Label("Código de Barras:"), 0, 0);
        formulario.add(campoCodigo, 1, 0);
        formulario.add(new Label("Descrição:"), 2, 0);
        formulario.add(campoDescricao, 3, 0);
        formulario.add(new Label("Preço de Venda:"), 0, 1);
        formulario.add(campoPreco, 1, 1);
        formulario.add(new Label("Estoque Atual:"), 2, 1);
        formulario.add(campoEstoque, 3, 1);
        formulario.add(ativo, 0, 2, 2, 1);
        formulario.setStyle("-fx-background-color: #0f172a;");
        VBox conteudo = new VBox(10, filtro, tabela, new Label("Novo Produto / Editar Selecionado"), formulario);
        conteudo.setPadding(new javafx.geometry.Insets(12));
        conteudo.setStyle("-fx-background-color: #0f172a;");
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Gestão Rápida de Produtos (F7)");
        dialog.setHeaderText("Cadastre produtos, ajuste preços e reponha estoque");
        dialog.initOwner(rootPane.getScene().getWindow());
        aplicarTemaEscuro(dialog);
        dialog.getDialogPane().setContent(conteudo);
        dialog.getDialogPane().setPrefSize(1050, 720);
        ButtonType novo = new ButtonType("Novo Produto", ButtonBar.ButtonData.OTHER);
        ButtonType salvar = new ButtonType("Salvar Produto", ButtonBar.ButtonData.OK_DONE);
        ButtonType repor = new ButtonType("+ Repor Estoque", ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().setAll(novo, salvar, repor, ButtonType.CANCEL);
        atualizarListaProdutos("", produtos);
        filtro.textProperty().addListener((obs, anterior, termo) -> atualizarListaProdutos(termo, produtos));
        tabela.getSelectionModel().selectedItemProperty().addListener((obs, anterior, produto) -> {
            if (produto != null) {
                campoCodigo.setText(produto.getCodigoBarras() == null ? "" : produto.getCodigoBarras());
                campoDescricao.setText(produto.getDescricao());
                campoPreco.setText(produto.getPrecoVenda().toPlainString().replace('.', ','));
                campoEstoque.setText(produto.getEstoqueAtual().toPlainString().replace('.', ','));
                ativo.setSelected(Boolean.TRUE.equals(produto.getAtivo()));
            }
        });
        Button botaoNovo = (Button) dialog.getDialogPane().lookupButton(novo);
        botaoNovo.addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            tabela.getSelectionModel().clearSelection();
            campoCodigo.clear();
            campoDescricao.clear();
            campoPreco.clear();
            campoEstoque.setText("0,000");
            ativo.setSelected(true);
            campoCodigo.requestFocus();
        });
        Button botaoSalvar = (Button) dialog.getDialogPane().lookupButton(salvar);
        botaoSalvar.addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            Produto selecionado = tabela.getSelectionModel().getSelectedItem();
            Produto produto = selecionado == null ? new Produto() : selecionado;
            BigDecimal preco = lerValor(campoPreco.getText());
            BigDecimal estoque = lerQuantidade(campoEstoque.getText());
            if (preco == null || estoque == null) {
                mostrarErro("Informe preço e estoque em formatos válidos.");
                return;
            }
            produto.setCodigoBarras(campoCodigo.getText());
            produto.setDescricao(campoDescricao.getText());
            produto.setPrecoVenda(preco);
            produto.setEstoqueAtual(estoque);
            produto.setAtivo(ativo.isSelected());
            try {
                Produto salvo = produtoService.salvarOuAtualizar(produto);
                atualizarListaProdutos(filtro.getText(), produtos);
                produtos.stream().filter(p -> p.getId().equals(salvo.getId())).findFirst().ifPresent(p -> tabela.getSelectionModel().select(p));
            } catch (RuntimeException erro) {
                mostrarErro("Não foi possível salvar o produto: " + erro.getMessage());
            }
        });
        Button botaoRepor = (Button) dialog.getDialogPane().lookupButton(repor);
        botaoRepor.addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            Produto selecionado = tabela.getSelectionModel().getSelectedItem();
            if (selecionado == null) {
                mostrarErro("Selecione um produto antes de repor o estoque.");
                return;
            }
            TextInputDialog entrada = new TextInputDialog("1,000");
            entrada.setTitle("Reposição de Estoque");
            entrada.setHeaderText("Produto: " + selecionado.getDescricao());
            entrada.setContentText("Quantidade de entrada:");
            aplicarTemaEscuro(entrada);
            Optional<String> quantidadeDigitada = entrada.showAndWait();
            if (quantidadeDigitada.isEmpty()) {
                return;
            }
            BigDecimal quantidade = lerQuantidade(quantidadeDigitada.get());
            if (quantidade == null || quantidade.signum() <= 0) {
                mostrarErro("Informe uma quantidade maior que zero.");
                return;
            }
            try {
                Produto atualizado = produtoService.reporEstoque(selecionado.getId(), quantidade);
                atualizarListaProdutos(filtro.getText(), produtos);
                produtos.stream().filter(p -> p.getId().equals(atualizado.getId())).findFirst().ifPresent(p -> tabela.getSelectionModel().select(p));
            } catch (RuntimeException erro) {
                mostrarErro("Não foi possível repor o estoque: " + erro.getMessage());
            }
        });
        dialog.getDialogPane().addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
            if (evento.getCode() == KeyCode.ESCAPE) {
                dialog.close();
                evento.consume();
            }
        });
        dialog.setOnShown(evento -> Platform.runLater(filtro::requestFocus));
        try {
            dialog.showAndWait();
        } finally {
            txtCodigoBarras.requestFocus();
        }
    }

    /** Atualiza a lista com produtos ativos ou inativos. */
    private void atualizarListaProdutos(String filtro, ObservableList<Produto> produtos) {
        String termo = filtro == null ? "" : filtro.trim();
        produtos.setAll(produtoRepository.findTop100ByDescricaoContainingIgnoreCaseOrCodigoBarrasContainingOrderByDescricaoAsc(termo, termo));
    }

    /** Converte estoque digitado em unidade com três casas decimais. */
    private BigDecimal lerQuantidade(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String normalizado = texto.trim().replaceAll("\\s", "");
        if (normalizado.contains(",")) {
            normalizado = normalizado.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(normalizado).setScale(3, RoundingMode.HALF_UP);
        } catch (NumberFormatException erro) {
            return null;
        }
    }

    /**
     * Disparado quando o operador bipa um produto ou aperta ENTER no campo de código.
     */
    @FXML
    public void aoPressionarEnterCodigo() {
        if (!exigirCaixaAberto()) return;
        String entrada = txtCodigoBarras.getText().trim();
        txtCodigoBarras.clear();
        lblMensagemErro.setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
        lblMensagemErro.setText("");

        if (entrada.isEmpty()) return;

        BigDecimal quantidade = BigDecimal.ONE;
        String codigo = entrada;

        if (entrada.contains("*")) {
            String[] partes = entrada.split("\\*", 2);
            try {
                quantidade = new BigDecimal(partes[0].replace(",", "."));
                codigo = partes[1].trim();
            } catch (NumberFormatException e) {
                lblMensagemErro.setText("Quantidade inválida antes do '*'.");
                return;
            }
        }

        Optional<Produto> produtoOpt = produtoRepository.findByCodigoBarrasAndAtivoTrue(codigo);
        if (produtoOpt.isEmpty()) {
            lblMensagemErro.setText("Produto não encontrado: " + codigo);
            return;
        }

        registrarItem(produtoOpt.get(), quantidade);
    }

    /**
     * Calcula o subtotal do item, adiciona na tabela do cupom e atualiza os visores de destaque.
     */
    private void registrarItem(Produto produto, BigDecimal quantidade) {
        if (!exigirCaixaAberto()) return;
        if (quantidade == null || quantidade.stripTrailingZeros().scale() > 3) {
            mostrarErroInline("Informe quantidade com até três casas decimais.");
            return;
        }
        BigDecimal quantidadeNoCupom = itensCupom.stream()
                .filter(item -> Objects.equals(item.produtoId(), produto.getId()))
                .map(ItemCupomRow::quantidade)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal quantidadeSolicitada = quantidadeNoCupom.add(quantidade);
        BigDecimal estoqueDisponivel = produto.getEstoqueAtual() == null
                ? BigDecimal.ZERO : produto.getEstoqueAtual();
        if (quantidade.signum() <= 0 || quantidadeSolicitada.compareTo(estoqueDisponivel) > 0) {
            mostrarErroInline("Saldo disponível de " + produto.getDescricao() + ": " + estoqueDisponivel);
            return;
        }
        BigDecimal subtotalItem = produto.getPrecoVenda()
                .multiply(quantidade)
                .setScale(2, RoundingMode.HALF_UP);

        int numeroItem = itensCupom.size() + 1;
        ItemCupomRow linha = new ItemCupomRow(
                numeroItem,
                produto.getId(),
                produto.getCodigoBarras(),
                produto.getDescricao(),
                quantidade,
                produto.getPrecoVenda(),
                subtotalItem
        );

        itensCupom.add(linha);
        tabelaItens.scrollTo(linha);

        lblStatusCaixa.setText("VENDA EM ANDAMENTO");
        lblUltimoProduto.setText(produto.getDescricao());
        lblUltimaQtd.setText(String.format("%.3f", quantidade));
        lblUltimoUnitario.setText(moedaFormat.format(produto.getPrecoVenda()));
        lblUltimoTotal.setText(moedaFormat.format(subtotalItem));

        atualizarTotais();
    }

    /**
     * Soma todos os subitens do cupom e exibe o total geral da venda.
     */
    private void atualizarTotais() {
        BigDecimal totalGeral = itensCupom.stream()
                .map(ItemCupomRow::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        lblTotalItens.setText(String.valueOf(itensCupom.size()));
        lblSubtotalGeral.setText(moedaFormat.format(totalGeral));
    }

    /**
     * Estorna o último item lançado no cupom (Atalho F4).
     */
    private void cancelarUltimoItem() {
        if (!itensCupom.isEmpty()) {
            itensCupom.removeLast();
            atualizarTotais();
            lblMensagemErro.setStyle("-fx-text-fill: #fbbf24; -fx-font-weight: bold;");
            lblMensagemErro.setText("Último item removido.");
        }
    }

    /**
     * Cancela a venda atual e reseta a tela para o próximo cliente (Atalho F8).
     */
    private void limparVenda() {
        itensCupom.clear();
        atualizarTotais();
        cpfClienteAtual = null;
        lblCpfCliente.setText("Não informado (F6)");
        atualizarStatusCaixa();
        lblUltimoProduto.setText("Aguardando produto...");
        lblUltimaQtd.setText("0,000");
        lblUltimoUnitario.setText("R$ 0,00");
        lblUltimoTotal.setText("R$ 0,00");
        txtCodigoBarras.requestFocus();
    }

    /** Exibe as vendas recentes e oferece a reimpressão do comprovante. */
    private void abrirHistoricoVendas() {
        try {
            List<Venda> vendas = vendaService.listarUltimasVendas();
            ObservableList<Venda> dadosVendas = FXCollections.observableArrayList(vendas);
            TableView<Venda> tabelaVendas = new TableView<>(dadosVendas);
            TableColumn<Venda, String> colunaNumero = new TableColumn<>("Venda Nº");
            colunaNumero.setCellValueFactory(celula -> new SimpleStringProperty(String.valueOf(celula.getValue().getId())));
            colunaNumero.setPrefWidth(90);
            DateTimeFormatter formatoData = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
            TableColumn<Venda, String> colunaData = new TableColumn<>("Data/Hora");
            colunaData.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getDataHora().format(formatoData)));
            colunaData.setPrefWidth(170);
            TableColumn<Venda, String> colunaTotal = new TableColumn<>("Total");
            colunaTotal.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getValorTotal())));
            colunaTotal.setPrefWidth(130);
            TableColumn<Venda, String> colunaValorPago = new TableColumn<>("Valor Pago");
            colunaValorPago.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getValorPago())));
            colunaValorPago.setPrefWidth(130);
            TableColumn<Venda, String> colunaTroco = new TableColumn<>("Troco");
            colunaTroco.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getTroco())));
            colunaTroco.setPrefWidth(110);
            TableColumn<Venda, String> colunaCpf = new TableColumn<>("CPF");
            colunaCpf.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getCpfCliente() == null ? "" : celula.getValue().getCpfCliente()));
            colunaCpf.setPrefWidth(130);
            TableColumn<Venda, String> colunaPagamento = new TableColumn<>("Pagamento");
            colunaPagamento.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getFormaPagamento()));
            colunaPagamento.setPrefWidth(150);
            tabelaVendas.getColumns().addAll(colunaNumero, colunaData, colunaPagamento, colunaTotal, colunaValorPago, colunaTroco, colunaCpf);
            tabelaVendas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            tabelaVendas.setPlaceholder(new Label("Nenhuma venda encontrada"));
            tabelaVendas.setPrefHeight(280);
            tabelaVendas.setStyle("-fx-control-inner-background: #0f172a; -fx-background-color: #0f172a; -fx-text-background-color: #f8fafc; -fx-table-cell-border-color: #334155;");
            NumberFormat quantidadeFormat = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
            quantidadeFormat.setMinimumFractionDigits(3);
            quantidadeFormat.setMaximumFractionDigits(3);
            TableView<ItemVenda> tabelaItens = new TableView<>(FXCollections.observableArrayList());
            TableColumn<ItemVenda, String> colunaCodigo = new TableColumn<>("Código");
            colunaCodigo.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getProduto().getCodigoBarras() == null ? "" : celula.getValue().getProduto().getCodigoBarras()));
            colunaCodigo.setPrefWidth(130);
            TableColumn<ItemVenda, String> colunaProduto = new TableColumn<>("Produto");
            colunaProduto.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getProduto().getDescricao()));
            colunaProduto.setPrefWidth(280);
            TableColumn<ItemVenda, String> colunaQuantidade = new TableColumn<>("Qtd.");
            colunaQuantidade.setCellValueFactory(celula -> new SimpleStringProperty(quantidadeFormat.format(celula.getValue().getQuantidade())));
            colunaQuantidade.setPrefWidth(90);
            TableColumn<ItemVenda, String> colunaUnitario = new TableColumn<>("Unitário");
            colunaUnitario.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getPrecoUnitario())));
            colunaUnitario.setPrefWidth(120);
            TableColumn<ItemVenda, String> colunaSubtotal = new TableColumn<>("Subtotal");
            colunaSubtotal.setCellValueFactory(celula -> new SimpleStringProperty(moedaFormat.format(celula.getValue().getSubtotal())));
            colunaSubtotal.setPrefWidth(120);
            tabelaItens.getColumns().addAll(colunaCodigo, colunaProduto, colunaQuantidade, colunaUnitario, colunaSubtotal);
            tabelaItens.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            tabelaItens.setPlaceholder(new Label("Selecione uma venda para ver os itens"));
            tabelaItens.setPrefHeight(190);
            tabelaItens.setStyle("-fx-control-inner-background: #0f172a; -fx-background-color: #0f172a; -fx-text-background-color: #f8fafc; -fx-table-cell-border-color: #334155;");
            tabelaVendas.getSelectionModel().selectedItemProperty().addListener((observavel, anterior, venda) -> tabelaItens.getItems().setAll(venda == null ? List.of() : venda.getItens()));
            VBox conteudo = new VBox(10, new Label("Vendas recentes"), tabelaVendas, new Label("Itens da venda selecionada"), tabelaItens);
            conteudo.setPadding(new javafx.geometry.Insets(12));
            conteudo.setStyle("-fx-background-color: #0f172a;");
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Histórico de Vendas");
            dialog.setHeaderText("Últimas 50 vendas — selecione uma venda para reimprimir");
            dialog.initOwner(rootPane.getScene().getWindow());
            aplicarTemaEscuro(dialog);
            dialog.getDialogPane().setContent(conteudo);
            dialog.getDialogPane().setPrefWidth(1150);
            ButtonType btnReimprimir = new ButtonType("Reimprimir", ButtonBar.ButtonData.OTHER);
            dialog.getDialogPane().getButtonTypes().setAll(btnReimprimir, ButtonType.CANCEL);
            Button botaoReimprimir = (Button) dialog.getDialogPane().lookupButton(btnReimprimir);
            botaoReimprimir.setDisable(true);
            tabelaVendas.getSelectionModel().selectedItemProperty().addListener((observavel, anterior, venda) -> botaoReimprimir.setDisable(venda == null));
            if (!vendas.isEmpty()) {
                tabelaVendas.getSelectionModel().selectFirst();
            }
            dialog.setOnShown(evento -> Platform.runLater(tabelaVendas::requestFocus));
            botaoReimprimir.addEventFilter(ActionEvent.ACTION, evento -> {
                evento.consume();
                Venda vendaSelecionada = tabelaVendas.getSelectionModel().getSelectedItem();
                if (vendaSelecionada != null) {
                    reimprimirVenda(vendaSelecionada);
                }
            });
            dialog.getDialogPane().addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
                if (evento.getCode() == KeyCode.ENTER) {
                    botaoReimprimir.fire();
                    evento.consume();
                } else if (evento.getCode() == KeyCode.ESCAPE) {
                    dialog.close();
                    evento.consume();
                }
            });
            dialog.showAndWait();
        } catch (RuntimeException erro) {
            mostrarErro("Não foi possível carregar o histórico de vendas: " + erro.getMessage());
        } finally {
            txtCodigoBarras.requestFocus();
        }
    }

    /** Recria o comprovante armazenado e abre as opções de impressão. */
    private void reimprimirVenda(Venda venda) {
        String textoCupom = cupomNaoFiscalService.gerarTextoCupom(venda);
        exibirModalComprovante(venda, textoCupom);
    }

    /** Aplica o tema escuro do PDV a um diálogo JavaFX. */
    private void aplicarTemaEscuro(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().addAll(rootPane.getScene().getStylesheets());
        dialog.getDialogPane().setStyle("-fx-background-color: #0f172a; -fx-text-fill: #f8fafc;");
    }

    /** Exibe os indicadores e relatórios de venda do período selecionado. */
    private void abrirDashboardGerencial() {
        if (!authService.isAdmin() && !autorizarSupervisor()) return;

        LocalDate hoje = LocalDate.now();
        DatePicker dataInicio = new DatePicker(hoje);
        DatePicker dataFim = new DatePicker(hoje);
        Label faturamento = new Label("R$ 0,00");
        Label vendas = new Label("0");
        Label ticketMedio = new Label("R$ 0,00");
        TableView<ResumoPagamentoRow> tabelaPagamentos = new TableView<>();
        tabelaPagamentos.getColumns().setAll(
                coluna("Forma de pagamento", ResumoPagamentoRow::formaPagamento),
                coluna("Vendas", row -> String.valueOf(row.quantidadeVendas())),
                coluna("Total", row -> moedaFormat.format(row.total())));
        tabelaPagamentos.setPlaceholder(new Label("Sem vendas no período"));
        tabelaPagamentos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabelaPagamentos.setStyle(estiloTabelaDashboard());

        TableView<RankingProdutoRow> tabelaProdutos = new TableView<>();
        tabelaProdutos.getColumns().setAll(
                coluna("Código", row -> Objects.toString(row.codigoBarras(), "")),
                coluna("Produto", RankingProdutoRow::descricao),
                coluna("Qtd.", row -> NumberFormat.getNumberInstance(Locale.of("pt", "BR"))
                        .format(row.quantidadeVendida())),
                coluna("Faturamento", row -> moedaFormat.format(row.faturamento())));
        tabelaProdutos.setPlaceholder(new Label("Sem produtos vendidos no período"));
        tabelaProdutos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabelaProdutos.setStyle(estiloTabelaDashboard());

        HBox indicadores = new HBox(14,
                criarCardDashboard("Faturamento Total", faturamento),
                criarCardDashboard("Vendas Concluídas", vendas),
                criarCardDashboard("Ticket Médio", ticketMedio));
        HBox tabelas = new HBox(14,
                criarPainelTabela("Faturamento por Forma de Pagamento", tabelaPagamentos),
                criarPainelTabela("Top 10 Produtos Mais Vendidos", tabelaProdutos));
        VBox conteudo = new VBox(16);
        conteudo.setPadding(new javafx.geometry.Insets(16));
        conteudo.setStyle("-fx-background-color: #0f172a;");

        Button hojeButton = new Button("Hoje");
        Button seteDiasButton = new Button("7 Dias");
        Button mesButton = new Button("Mês Atual");
        Button filtrarButton = new Button("Filtrar");
        Button backupButton = new Button("Backup Banco (.SQL)");
        for (Button botao : List.of(hojeButton, seteDiasButton, mesButton, filtrarButton, backupButton)) {
            botao.setStyle("-fx-background-color: #0284c7; -fx-text-fill: #f8fafc; -fx-font-weight: bold;");
        }

        HBox filtros = new HBox(10,
                campoData("Data Inicial", dataInicio), campoData("Data Final", dataFim),
                hojeButton, seteDiasButton, mesButton, filtrarButton, backupButton);
        filtros.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        filtros.setStyle("-fx-background-color: #1e293b; -fx-padding: 14; -fx-background-radius: 8;");
        conteudo.getChildren().addAll(filtros, indicadores, tabelas);
        HBox.setHgrow(tabelas.getChildren().get(0), javafx.scene.layout.Priority.ALWAYS);
        HBox.setHgrow(tabelas.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);
        VBox.setVgrow(tabelas, javafx.scene.layout.Priority.ALWAYS);

        AtomicReference<DashboardResumo> resumoAtual = new AtomicReference<>();
        AtomicReference<LocalDate> inicioAtual = new AtomicReference<>(hoje);
        AtomicReference<LocalDate> fimAtual = new AtomicReference<>(hoje);
        Runnable aplicarFiltro = () -> {
            LocalDate inicio = dataInicio.getValue();
            LocalDate fim = dataFim.getValue();
            if (inicio == null || fim == null || fim.isBefore(inicio)) {
                mostrarErro("Informe datas válidas; a data final deve ser igual ou posterior à inicial.");
                return;
            }
            try {
                DashboardResumo resumo = relatorioService.gerarDashboard(inicio, fim);
                resumoAtual.set(resumo);
                inicioAtual.set(inicio);
                fimAtual.set(fim);
                faturamento.setText(moedaFormat.format(resumo.faturamentoTotal()));
                vendas.setText(String.valueOf(resumo.totalVendas()));
                ticketMedio.setText(moedaFormat.format(resumo.ticketMedio()));
                tabelaPagamentos.getItems().setAll(resumo.porPagamento());
                tabelaProdutos.getItems().setAll(resumo.topProdutos());
            } catch (RuntimeException erro) {
                mostrarErro("Não foi possível carregar o relatório: " + erro.getMessage());
            }
        };

        hojeButton.setOnAction(event -> {
            dataInicio.setValue(hoje);
            dataFim.setValue(hoje);
            aplicarFiltro.run();
        });
        seteDiasButton.setOnAction(event -> {
            dataInicio.setValue(hoje.minusDays(6));
            dataFim.setValue(hoje);
            aplicarFiltro.run();
        });
        mesButton.setOnAction(event -> {
            dataInicio.setValue(hoje.withDayOfMonth(1));
            dataFim.setValue(hoje);
            aplicarFiltro.run();
        });
        filtrarButton.setOnAction(event -> aplicarFiltro.run());
        backupButton.setOnAction(event -> executarBackupBanco());

        ButtonType exportar = new ButtonType("Exportar Relatório TXT", ButtonBar.ButtonData.OTHER);
        ButtonType fechar = new ButtonType("Fechar (Esc)", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Dashboard Gerencial");
        dialog.setHeaderText("Relatórios de Vendas");
        dialog.initOwner(rootPane.getScene().getWindow());
        dialog.setResizable(true);
        dialog.getDialogPane().setPrefSize(1120, 700);
        dialog.getDialogPane().setContent(conteudo);
        dialog.getDialogPane().getButtonTypes().setAll(exportar, fechar);
        aplicarTemaEscuro(dialog);
        dialog.setOnShown(event -> aplicarFiltro.run());

        Button botaoExportar = (Button) dialog.getDialogPane().lookupButton(exportar);
        botaoExportar.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (resumoAtual.get() == null) return;
            try {
                Path arquivo = relatorioService.exportarRelatorioTxt(
                        inicioAtual.get(), fimAtual.get(), resumoAtual.get());
                Alert sucesso = new Alert(Alert.AlertType.INFORMATION);
                sucesso.setTitle("Relatório exportado");
                sucesso.setHeaderText("Arquivo salvo com sucesso");
                sucesso.setContentText(arquivo.toString());
                sucesso.initOwner(dialog.getDialogPane().getScene().getWindow());
                aplicarTemaEscuro(sucesso);
                sucesso.showAndWait();
            } catch (IOException erro) {
                mostrarErro("Não foi possível exportar o relatório: " + erro.getMessage());
            }
        });
        dialog.showAndWait();
        Platform.runLater(txtCodigoBarras::requestFocus);
    }

    private VBox campoData(String titulo, DatePicker seletor) {
        Label label = new Label(titulo);
        label.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold;");
        seletor.setStyle("-fx-background-color: #0f172a; -fx-text-fill: #f8fafc;");
        return new VBox(5, label, seletor);
    }

    private VBox criarCardDashboard(String titulo, Label valor) {
        Label label = new Label(titulo);
        label.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 13px;");
        valor.setStyle("-fx-text-fill: #f8fafc; -fx-font-size: 24px; -fx-font-weight: bold;");
        VBox card = new VBox(8, label, valor);
        card.setStyle("-fx-background-color: #1e293b; -fx-padding: 18; -fx-background-radius: 8;");
        card.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(card, javafx.scene.layout.Priority.ALWAYS);
        return card;
    }

    private VBox criarPainelTabela(String titulo, TableView<?> tabela) {
        Label label = new Label(titulo);
        label.setStyle("-fx-text-fill: #f8fafc; -fx-font-size: 15px; -fx-font-weight: bold;");
        VBox painel = new VBox(10, label, tabela);
        painel.setStyle("-fx-background-color: #1e293b; -fx-padding: 14; -fx-background-radius: 8;");
        painel.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(tabela, javafx.scene.layout.Priority.ALWAYS);
        return painel;
    }

    private <T> TableColumn<T, String> coluna(String titulo, Function<T, String> valor) {
        TableColumn<T, String> coluna = new TableColumn<>(titulo);
        coluna.setCellValueFactory(celula -> new SimpleStringProperty(valor.apply(celula.getValue())));
        return coluna;
    }

    private String estiloTabelaDashboard() {
        return "-fx-control-inner-background: #0f172a; -fx-background-color: #0f172a; "
                + "-fx-text-background-color: #f8fafc; -fx-table-cell-border-color: #334155;";
    }

    /** Abre o menu F10 e mostra o status atual do turno. */
    private void abrirMenuCaixa() {
        try {
            Optional<Caixa> caixaAberto = caixaService.buscarCaixaAberto();
            String textoStatus = caixaAberto.map(caixa -> "CAIXA ABERTO • Nº " + caixa.getId() + " • Fundo " + moedaFormat.format(caixa.getValorInicial())).orElse("CAIXA FECHADO");
            Label status = new Label(textoStatus);
            status.setStyle("-fx-text-fill: #f8fafc; -fx-font-size: 16px; -fx-font-weight: bold;");
            VBox conteudo = new VBox(12, status);
            conteudo.setPadding(new javafx.geometry.Insets(16));
            conteudo.setStyle("-fx-background-color: #0f172a;");
            if (caixaAberto.isPresent()) {
                Label abertura = new Label("Abertura: " + caixaAberto.get().getDataAbertura().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));
                abertura.setStyle("-fx-text-fill: #e2e8f0;");
                conteudo.getChildren().add(abertura);
            }
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Controle Operacional de Caixa (F10)");
            dialog.setHeaderText("Status do turno e operações disponíveis");
            dialog.initOwner(rootPane.getScene().getWindow());
            dialog.getDialogPane().setContent(conteudo);
            aplicarTemaEscuro(dialog);
            ButtonType abrir = new ButtonType("Abrir Caixa", ButtonBar.ButtonData.OTHER);
            ButtonType movimentar = new ButtonType("Sangria / Suprimento", ButtonBar.ButtonData.OTHER);
            ButtonType fechar = new ButtonType("Fechar Caixa", ButtonBar.ButtonData.OTHER);
            ButtonType backup = new ButtonType("Backup Banco (.SQL)", ButtonBar.ButtonData.OTHER);
            if (caixaAberto.isPresent()) {
                dialog.getDialogPane().getButtonTypes().setAll(movimentar, fechar, backup, ButtonType.CANCEL);
            } else {
                dialog.getDialogPane().getButtonTypes().setAll(abrir, backup, ButtonType.CANCEL);
            }
            Optional<ButtonType> acao = dialog.showAndWait();
            if (acao.isPresent() && acao.get() == abrir) {
                abrirDialogoAberturaCaixa();
            } else if (acao.isPresent() && acao.get() == movimentar) {
                if (authService.isAdmin() || autorizarSupervisor()) abrirDialogoMovimentacaoCaixa();
            } else if (acao.isPresent() && acao.get() == fechar) {
                if (authService.isAdmin() || autorizarSupervisor()) confirmarFechamentoCaixa();
            } else if (acao.isPresent() && acao.get() == backup) {
                gerarBackupComAutorizacao();
            }
        } catch (RuntimeException erro) {
            mostrarErro("Falha no controle de caixa: " + erro.getMessage());
        } finally {
            atualizarStatusCaixa();
            txtCodigoBarras.requestFocus();
        }
    }

    /** Solicita o fundo inicial e abre o turno de caixa. */
    private void abrirDialogoAberturaCaixa() {
        TextInputDialog dialog = new TextInputDialog("0,00");
        dialog.setTitle("Abrir Caixa");
        aplicarTemaEscuro(dialog);
        dialog.setHeaderText("Informe o fundo de troco inicial");
        dialog.setContentText("Valor inicial (R$):");
        Optional<String> entrada = dialog.showAndWait();
        if (entrada.isEmpty()) {
            return;
        }
        BigDecimal valor = lerValor(entrada.get());
        if (valor == null || valor.signum() < 0) {
            mostrarErro("Informe um fundo inicial válido e não negativo.");
            return;
        }
        try {
            Caixa caixa = caixaService.abrirCaixa(valor);
            Alert sucesso = new Alert(Alert.AlertType.INFORMATION);
            aplicarTemaEscuro(sucesso);
            sucesso.setTitle("Caixa aberto");
            sucesso.setHeaderText("Turno " + caixa.getId() + " aberto com sucesso");
            sucesso.setContentText("Fundo inicial: " + moedaFormat.format(caixa.getValorInicial()));
            sucesso.showAndWait();
        } catch (RuntimeException erro) {
            mostrarErro("Não foi possível abrir o caixa: " + erro.getMessage());
        }
    }

    /** Registra uma sangria ou um suprimento no turno aberto. */
    private void abrirDialogoMovimentacaoCaixa() {
        ComboBox<String> tipo = new ComboBox<>(FXCollections.observableArrayList("SANGRIA", "SUPRIMENTO"));
        tipo.getSelectionModel().selectFirst();
        TextField campoValor = new TextField();
        campoValor.setPromptText("0,00");
        TextArea campoObservacao = new TextArea();
        campoObservacao.setPromptText("Motivo da movimentação");
        campoObservacao.setPrefRowCount(3);
        GridPane formulario = new GridPane();
        formulario.setHgap(10);
        formulario.setVgap(10);
        formulario.add(new Label("Tipo:"), 0, 0);
        formulario.add(tipo, 1, 0);
        formulario.add(new Label("Valor (R$):"), 0, 1);
        formulario.add(campoValor, 1, 1);
        formulario.add(new Label("Observação:"), 0, 2);
        formulario.add(campoObservacao, 1, 2);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Sangria / Suprimento");
        dialog.setHeaderText("Registre uma movimentação do turno aberto");
        dialog.initOwner(rootPane.getScene().getWindow());
        dialog.getDialogPane().setContent(formulario);
        aplicarTemaEscuro(dialog);
        ButtonType salvar = new ButtonType("Registrar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(salvar, ButtonType.CANCEL);
        Optional<ButtonType> resultado = dialog.showAndWait();
        if (resultado.isEmpty() || resultado.get() != salvar) {
            return;
        }
        BigDecimal valor = lerValor(campoValor.getText());
        if (valor == null || valor.signum() <= 0) {
            mostrarErro("Informe um valor de movimentação maior que zero.");
            return;
        }
        try {
            MovimentacaoCaixa movimentacao = caixaService.registrarMovimentacao(tipo.getValue(), valor, campoObservacao.getText());
            Alert sucesso = new Alert(Alert.AlertType.INFORMATION);
            sucesso.setTitle("Movimentação registrada");
            sucesso.setHeaderText(movimentacao.getTipo() + " registrada com sucesso");
            sucesso.setContentText("Valor: " + moedaFormat.format(movimentacao.getValor()));
            sucesso.showAndWait();
        } catch (RuntimeException erro) {
            mostrarErro("Não foi possível registrar a movimentação: " + erro.getMessage());
        }
    }

    /** Calcula o balanço, pede confirmação e fecha o turno. */
    private void confirmarFechamentoCaixa() {
        try {
            if (!itensCupom.isEmpty()) {
                mostrarErro("Finalize ou cancele a venda atual antes de fechar o caixa.");
                return;
            }
            CaixaService.ResumoFechamento previa = caixaService.preverFechamento();
            TextInputDialog contagem = new TextInputDialog();
            contagem.setTitle("Conferência física do caixa");
            contagem.setHeaderText(String.format(Locale.of("pt", "BR"),
                    "Fundo inicial: %s%nVendas em dinheiro: %s%nSuprimentos: %s%nSangrias: %s%nSaldo previsto: %s",
                    moedaFormat.format(previa.fundoInicial()), moedaFormat.format(previa.totalVendas()),
                    moedaFormat.format(previa.totalSuprimentos()), moedaFormat.format(previa.totalSangrias()),
                    moedaFormat.format(previa.saldoFinal())));
            contagem.setContentText("Valor efetivamente contado (R$):");
            contagem.initOwner(rootPane.getScene().getWindow());
            aplicarTemaEscuro(contagem);
            Optional<String> entrada = contagem.showAndWait();
            if (entrada.isEmpty()) return;
            BigDecimal contado = lerValor(entrada.get());
            if (contado == null || contado.signum() < 0) {
                mostrarErro("Informe um valor contado válido e não negativo.");
                return;
            }
            Alert confirmacao = new Alert(Alert.AlertType.CONFIRMATION);
            aplicarTemaEscuro(confirmacao);
            confirmacao.setTitle("Confirmar fechamento");
            confirmacao.setHeaderText("Saldo previsto: " + moedaFormat.format(previa.saldoFinal()));
            confirmacao.setContentText("Contado: " + moedaFormat.format(contado)
                    + "\nDiferença: " + moedaFormat.format(contado.subtract(previa.saldoFinal())));
            if (confirmacao.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
            CaixaService.ResumoFechamento resumo = caixaService.fecharCaixa(previa, contado);
            String conteudo = cupomNaoFiscalService.gerarTextoFechamentoCaixa(resumo, authService.getUsuarioLogado().getNome());
            atualizarStatusCaixa();
            exibirPreviaTermica("Fechamento de Caixa #" + resumo.caixaId(), conteudo,
                    () -> cupomNaoFiscalService.salvarArquivoFechamento(resumo.caixaId(), conteudo));
        } catch (RuntimeException erro) {
            mostrarErro("Não foi possível fechar o caixa: " + erro.getMessage());
        }
    }

    /**
     * Dispara o fluxo de fechamento de venda, pagamento e emissão de comprovante (Atalho F5).
     */
    private void abrirTelaPagamento() {
        if (!exigirCaixaAberto()) return;
        if (itensCupom.isEmpty()) {
            lblMensagemErro.setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
            lblMensagemErro.setText("Adicione pelo menos um item antes de finalizar (F5).");
            return;
        }

        BigDecimal total = calcularTotal();
        Label labelTotal = new Label("Total a pagar: " + moedaFormat.format(total));
        Label labelTroco = new Label();
        ComboBox<String> comboFormaPagamento = new ComboBox<>(FXCollections.observableArrayList(
                "DINHEIRO", "PIX", "CARTÃO DE DÉBITO", "CARTÃO DE CRÉDITO"));
        comboFormaPagamento.getSelectionModel().selectFirst();
        TextField campoValorRecebido = new TextField(total.toPlainString().replace('.', ','));
        campoValorRecebido.setPromptText("0,00");
        comboFormaPagamento.valueProperty().addListener((obs, anterior, atual) -> {
            boolean dinheiro = FormaPagamento.de(atual) == FormaPagamento.DINHEIRO;
            campoValorRecebido.setDisable(!dinheiro);
            if (!dinheiro) campoValorRecebido.setText(total.toPlainString().replace('.', ','));
        });

        atualizarIndicadorTroco(campoValorRecebido.getText(), total, labelTroco);
        campoValorRecebido.textProperty().addListener((observable, anterior, atual) ->
                atualizarIndicadorTroco(atual, total, labelTroco));

        GridPane conteudo = new GridPane();
        conteudo.setHgap(12);
        conteudo.setVgap(12);
        conteudo.add(labelTotal, 0, 0, 2, 1);
        conteudo.add(new Label("Forma de pagamento:"), 0, 1);
        conteudo.add(comboFormaPagamento, 1, 1);
        conteudo.add(new Label("Valor recebido:"), 0, 2);
        conteudo.add(campoValorRecebido, 1, 2);
        conteudo.add(new Label("Troco:"), 0, 3);
        conteudo.add(labelTroco, 1, 3);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Pagamento da venda");
        dialog.setHeaderText("Confira o pagamento antes de concluir");
        dialog.getDialogPane().setContent(conteudo);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.initOwner(rootPane.getScene().getWindow());

        Optional<ButtonType> resultado = dialog.showAndWait();
        if (resultado.isEmpty() || resultado.get() != ButtonType.OK) {
            txtCodigoBarras.requestFocus();
            return;
        }

        BigDecimal recebido = lerValor(campoValorRecebido.getText());
        if (recebido == null || recebido.compareTo(total) < 0) {
            mostrarErro("O valor recebido deve ser válido e igual ou maior que o total.");
            campoValorRecebido.requestFocus();
            return;
        }

        List<ItemCupomRow> itensVendidosCopia = List.copyOf(itensCupom);
        Venda vendaSalva;
        try {
            vendaSalva = vendaService.finalizarVenda(
                    itensVendidosCopia,
                    recebido,
                    comboFormaPagamento.getValue(),
                    cpfClienteAtual
            );
        } catch (RuntimeException erro) {
            mostrarErroInline("Não foi possível gravar a venda.");
            mostrarErro("Venda não registrada: " + erro.getMessage());
            txtCodigoBarras.requestFocus();
            return;
        }

        // A venda já está confirmada no banco. Uma falha no comprovante não autoriza
        // uma segunda tentativa de gravação.
        limparVenda();
        lblMensagemErro.setStyle("-fx-text-fill: #4ade80; -fx-font-weight: bold;");
        lblMensagemErro.setText("Venda #" + vendaSalva.getId() + " concluída! Troco: "
                + moedaFormat.format(vendaSalva.getTroco()));
        try {
            String textoCupom = cupomNaoFiscalService.gerarTextoCupom(vendaSalva);
            exibirModalComprovante(vendaSalva, textoCupom);
        } catch (RuntimeException erro) {
            mostrarErro("Venda #" + vendaSalva.getId()
                    + " já registrada. O comprovante não pôde ser exibido; utilize F12 para reimprimir.");
        }
    }

    /**
     * Solicita CPF/CNPJ opcional para associar à próxima venda (Atalho F6).
     */
    private void informarCpfCliente() {
        TextInputDialog dialog = new TextInputDialog(cpfClienteAtual == null ? "" : cpfClienteAtual);
        dialog.setTitle("CPF/CNPJ do consumidor");
        dialog.setHeaderText("Informe o documento do consumidor");
        dialog.setContentText("CPF/CNPJ (deixe vazio para remover):");
        Optional<String> documento = dialog.showAndWait();
        if (documento.isPresent()) {
            String informado = documento.get().trim().replaceAll("[.\\-/\\s]", "");
            if (!informado.isEmpty() && !informado.matches("\\d{11}|\\d{14}")) {
                mostrarErro("Informe um CPF com 11 dígitos ou CNPJ com 14 dígitos.");
                return;
            }
            cpfClienteAtual = informado.isEmpty() ? null : informado;
            lblCpfCliente.setText(cpfClienteAtual == null ? "Não informado (F6)" : cpfClienteAtual);
        }
        txtCodigoBarras.requestFocus();
    }

    /**
     * Calcula o valor total somando todos os subitens do cupom atual.
     */
    private BigDecimal calcularTotal() {
        return itensCupom.stream().map(ItemCupomRow::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Converte entrada em reais, aceitando vírgula ou ponto decimal.
     */
    private BigDecimal lerValor(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String normalizado = texto.trim().replace("R$", "").replaceAll("\\s", "");
        if (normalizado.contains(",")) {
            normalizado = normalizado.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(normalizado).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Atualiza o rótulo do modal com o troco em verde ou o valor faltante em vermelho.
     */
    private void atualizarIndicadorTroco(String texto, BigDecimal total, Label label) {
        BigDecimal recebido = lerValor(texto);
        if (recebido == null) {
            label.setText("Valor inválido");
            label.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
        } else if (recebido.compareTo(total) >= 0) {
            label.setText(moedaFormat.format(recebido.subtract(total)) + " de troco");
            label.setStyle("-fx-text-fill: #16a34a; -fx-font-weight: bold;");
        } else {
            label.setText(moedaFormat.format(total.subtract(recebido)) + " faltando");
            label.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
        }
    }

    /**
     * Exibe um alerta modal de erro de validação ou persistência.
     */
    private void mostrarErro(String mensagem) {
        Alert erro = new Alert(Alert.AlertType.ERROR);
        erro.setTitle("Fechamento de venda");
        erro.setHeaderText("Não foi possível concluir");
        erro.setContentText(mensagem);
        erro.showAndWait();
    }

    /**
     * Exibe o comprovante não fiscal estilizado como bobina térmica, permitindo salvar TXT ou imprimir.
     */
    private void exibirModalComprovante(Venda venda, String textoCupom) {
        exibirPreviaTermica("Comprovante Não Fiscal - Venda #" + venda.getId(), textoCupom,
                () -> cupomNaoFiscalService.salvarArquivoCupom(venda.getId(), textoCupom));
    }

    private void exibirPreviaTermica(String titulo, String conteudo, Exportador exportador) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(titulo);
        dialog.setHeaderText("Confira o documento antes de fechar a prévia:");
        ButtonType salvar = new ButtonType("Salvar TXT", ButtonBar.ButtonData.OTHER);
        ButtonType imprimir = new ButtonType("Imprimir", ButtonBar.ButtonData.OTHER);
        ButtonType fechar = new ButtonType("Fechar (Esc)", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(salvar, imprimir, fechar);

        VBox folha = new VBox(14);
        folha.setPadding(new javafx.geometry.Insets(20));
        folha.setStyle("-fx-background-color: #f4f4f0; -fx-border-color: #d1d5db; -fx-border-width: 1px;");
        Label texto = new Label(conteudo);
        texto.setWrapText(false);
        texto.setTextAlignment(javafx.scene.text.TextAlignment.LEFT);
        texto.setStyle("-fx-font-family: 'Consolas', 'Courier New', monospace; -fx-font-size: 12.5px; -fx-text-fill: #1f2937;");
        folha.getChildren().add(texto);
        ScrollPane scroll = new ScrollPane(folha);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportWidth(460);
        scroll.setPrefViewportHeight(560);
        dialog.getDialogPane().setContent(scroll);

        Button botaoSalvar = (Button) dialog.getDialogPane().lookupButton(salvar);
        botaoSalvar.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            try {
                Path caminho = exportador.salvar();
                lblMensagemErro.setStyle("-fx-text-fill: #4ade80; -fx-font-weight: bold;");
                lblMensagemErro.setText("TXT salvo em: " + caminho);
            } catch (Exception erro) {
                mostrarErroInline("Erro ao salvar TXT: " + erro.getMessage());
            }
        });
        Button botaoImprimir = (Button) dialog.getDialogPane().lookupButton(imprimir);
        botaoImprimir.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            try {
                Path caminho = exportador.salvar();
                if (!Desktop.isDesktopSupported()) throw new UnsupportedOperationException("Impressão não disponível neste computador.");
                Desktop.getDesktop().print(caminho.toFile());
            } catch (Exception erro) {
                mostrarErroInline("Falha na impressão: " + erro.getMessage());
            }
        });
        dialog.showAndWait();
        txtCodigoBarras.requestFocus();
    }

    private boolean exigirCaixaAberto() {
        if (caixaService.buscarCaixaAberto().isPresent()) {
            atualizarStatusCaixa(true);
            return true;
        }
        atualizarStatusCaixa(false);
        String mensagem = "Caixa fechado! Pressione F10 para abrir o turno antes de vender.";
        lblMensagemErro.setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
        lblMensagemErro.setText(mensagem);
        Alert alerta = new Alert(Alert.AlertType.ERROR, mensagem);
        alerta.setTitle("Caixa fechado");
        alerta.setHeaderText("Operação bloqueada");
        aplicarTemaEscuro(alerta);
        alerta.getDialogPane().lookup(".content.label").setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
        alerta.showAndWait();
        txtCodigoBarras.requestFocus();
        return false;
    }

    private void atualizarStatusCaixa() {
        atualizarStatusCaixa(caixaService.buscarCaixaAberto().isPresent());
    }

    private void atualizarStatusCaixa(boolean aberto) {
        lblStatusCaixa.setText(aberto ? "CAIXA LIVRE" : "CAIXA FECHADO");
        lblStatusCaixa.setStyle(aberto
                ? "-fx-background-color: #166534; -fx-text-fill: white;"
                : "-fx-background-color: #991b1b; -fx-text-fill: white;");
    }

    private void mostrarErroInline(String mensagem) {
        lblMensagemErro.setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
        lblMensagemErro.setText(mensagem);
    }

    @FunctionalInterface
    private interface Exportador {
        Path salvar() throws IOException;
    }

}
