package br.com.nexo.system.ui;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.service.ProdutoService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.scene.layout.GridPane;



/** Cadastro, edição e reposição de produtos. */
@Component
@org.springframework.context.annotation.Profile("!web")
public class GestaoProdutosDialog {
    private final ProdutoRepository produtoRepository;
    private final ProdutoService produtoService;
    private final NumberFormat moedaFormat = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));

    public GestaoProdutosDialog(ProdutoRepository produtoRepository, ProdutoService produtoService) {
        this.produtoRepository = produtoRepository;
        this.produtoService = produtoService;
    }

    public void mostrar(javafx.stage.Window owner, java.util.function.Consumer<Dialog<?>> tema,
            java.util.function.Consumer<String> erroUsuario, Runnable foco) {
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
        dialog.initOwner(owner);
        tema.accept(dialog);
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
            BigDecimal preco = EntradaNumerica.lerValor(campoPreco.getText());
            BigDecimal estoque = EntradaNumerica.lerQuantidade(campoEstoque.getText());
            if (preco == null || estoque == null) {
                erroUsuario.accept("Informe preço e estoque em formatos válidos.");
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
                erroUsuario.accept("Não foi possível salvar o produto: " + erro.getMessage());
            }
        });
        Button botaoRepor = (Button) dialog.getDialogPane().lookupButton(repor);
        botaoRepor.addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            Produto selecionado = tabela.getSelectionModel().getSelectedItem();
            if (selecionado == null) {
                erroUsuario.accept("Selecione um produto antes de repor o estoque.");
                return;
            }
            TextInputDialog entrada = new TextInputDialog("1,000");
            entrada.setTitle("Reposição de Estoque");
            entrada.setHeaderText("Produto: " + selecionado.getDescricao());
            entrada.setContentText("Quantidade de entrada:");
            tema.accept(entrada);
            Optional<String> quantidadeDigitada = entrada.showAndWait();
            if (quantidadeDigitada.isEmpty()) {
                return;
            }
            BigDecimal quantidade = EntradaNumerica.lerQuantidade(quantidadeDigitada.get());
            if (quantidade == null || quantidade.signum() <= 0) {
                erroUsuario.accept("Informe uma quantidade maior que zero.");
                return;
            }
            try {
                Produto atualizado = produtoService.reporEstoque(selecionado.getId(), quantidade);
                atualizarListaProdutos(filtro.getText(), produtos);
                produtos.stream().filter(p -> p.getId().equals(atualizado.getId())).findFirst().ifPresent(p -> tabela.getSelectionModel().select(p));
            } catch (RuntimeException erro) {
                erroUsuario.accept("Não foi possível repor o estoque: " + erro.getMessage());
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
            foco.run();
        }
    }

    /** Atualiza a lista com produtos ativos ou inativos. */
    private void atualizarListaProdutos(String filtro, ObservableList<Produto> produtos) {
        String termo = filtro == null ? "" : filtro.trim();
        produtos.setAll(produtoRepository.findTop100ByDescricaoContainingIgnoreCaseOrCodigoBarrasContainingOrderByDescricaoAsc(termo, termo));
    }

}
