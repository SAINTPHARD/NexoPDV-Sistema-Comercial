package br.com.nexo.system.ui;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.stereotype.Component;

import br.com.nexo.system.domain.ItemVenda;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.service.VendaService;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

/** Apresenta histórico sem carregar a lógica de vendas no controlador principal. */
@Component
@org.springframework.context.annotation.Profile("!web")
public class HistoricoVendasDialog {
    private final VendaService vendaService;
    private final NumberFormat moedaFormat = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
    public HistoricoVendasDialog(VendaService vendaService) { this.vendaService = vendaService; }

    /** Exibe as vendas recentes e oferece a reimpressão do comprovante. */
    public void mostrar(javafx.stage.Window owner, java.util.function.Consumer<Dialog<?>> tema,
            java.util.function.Consumer<Venda> reimprimir, java.util.function.Consumer<String> erroUsuario, Runnable foco) {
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
            colunaCpf.setCellValueFactory(celula -> new SimpleStringProperty(mascararDocumento(celula.getValue().getCpfCliente())));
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
            colunaCodigo.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getDescricaoSnapshot() != null ? Objects.toString(celula.getValue().getCodigoBarrasSnapshot(), "") : Objects.toString(celula.getValue().getProduto().getCodigoBarras(), "")));
            colunaCodigo.setPrefWidth(130);
            TableColumn<ItemVenda, String> colunaProduto = new TableColumn<>("Produto");
            colunaProduto.setCellValueFactory(celula -> new SimpleStringProperty(celula.getValue().getDescricaoSnapshot() != null ? celula.getValue().getDescricaoSnapshot() : celula.getValue().getProduto().getDescricao()));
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
            dialog.initOwner(owner);
            tema.accept(dialog);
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
                    reimprimir.accept(vendaSelecionada);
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
            erroUsuario.accept("Não foi possível carregar o histórico de vendas: " + erro.getMessage());
        } finally {
            foco.run();
        }
    }

    private static String mascararDocumento(String documento) {
        if (documento == null || documento.isBlank()) return "";
        return documento.length() > 4 ? "••••" + documento.substring(documento.length() - 4) : "••••";
    }
}
