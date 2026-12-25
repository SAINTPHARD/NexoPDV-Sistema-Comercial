package br.com.nexo.system.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.service.RelatorioService;
import br.com.nexo.system.service.RelatorioService.DashboardResumo;
import br.com.nexo.system.service.RelatorioService.ResumoPagamentoRow;
import br.com.nexo.system.service.RelatorioService.RankingProdutoRow;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Apresenta indicadores gerenciais e exporta relatórios. */
@Component
@org.springframework.context.annotation.Profile("!web")
public class DashboardGerencialDialog {
    private final RelatorioService relatorioService;
    private final NumberFormat moedaFormat = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
    public DashboardGerencialDialog(RelatorioService relatorioService) { this.relatorioService = relatorioService; }

    /** Exibe os indicadores e relatórios de venda do período selecionado. */
    public void mostrar(javafx.stage.Window owner, java.util.function.Consumer<Dialog<?>> tema,
            java.util.function.Consumer<String> erroUsuario, Runnable backup, Runnable foco) {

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
                criarPainelTabela("Top 10 Produtos por Faturamento", tabelaProdutos));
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
                erroUsuario.accept("Informe datas válidas; a data final deve ser igual ou posterior à inicial.");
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
                erroUsuario.accept("Não foi possível carregar o relatório: " + erro.getMessage());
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
        backupButton.setOnAction(event -> backup.run());

        ButtonType exportar = new ButtonType("Exportar Relatório TXT", ButtonBar.ButtonData.OTHER);
        ButtonType fechar = new ButtonType("Fechar (Esc)", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Dashboard Gerencial");
        dialog.setHeaderText("Relatórios de Vendas");
        dialog.initOwner(owner);
        dialog.setResizable(true);
        dialog.getDialogPane().setPrefSize(1120, 700);
        dialog.getDialogPane().setContent(conteudo);
        dialog.getDialogPane().getButtonTypes().setAll(exportar, fechar);
        tema.accept(dialog);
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
                tema.accept(sucesso);
                sucesso.showAndWait();
            } catch (IOException erro) {
                erroUsuario.accept("Não foi possível exportar o relatório: " + erro.getMessage());
            }
        });
        dialog.showAndWait();
        Platform.runLater(foco);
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

}
