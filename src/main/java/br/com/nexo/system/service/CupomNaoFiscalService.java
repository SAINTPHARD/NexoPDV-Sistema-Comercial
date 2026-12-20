package br.com.nexo.system.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

import br.com.nexo.system.domain.MovimentacaoCaixa;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.service.CaixaService.ResumoFechamento;
import br.com.nexo.system.dto.ItemCupomRow;

/** Gera comprovantes de venda e fechamento para impressão térmica. */
@Service
public class CupomNaoFiscalService {
    private static final int LARGURA = 48;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");


    /** Gera o comprovante compacto da venda. */
    public String gerarTextoCupom(Venda venda, List<ItemCupomRow> itens) {
        return gerarTextoCupom(venda, itens, venda.getOperadorNome() == null ? "Não registrado" : venda.getOperadorNome());
    }

    public String gerarTextoCupom(Venda venda) {
        var linhas = new java.util.ArrayList<ItemCupomRow>();
        int numero = 1;
        for (var item : venda.getItens()) {
            if (Boolean.TRUE.equals(item.getCancelado())) continue;
            var produto = item.getProduto();
            linhas.add(new ItemCupomRow(numero++, produto.getId(),
                    item.getDescricaoSnapshot() != null ? item.getCodigoBarrasSnapshot() : produto.getCodigoBarras(),
                    item.getDescricaoSnapshot() != null ? item.getDescricaoSnapshot() : produto.getDescricao(),
                    item.getQuantidade(), item.getPrecoUnitario(), item.getSubtotal()));
        }
        return gerarTextoCupom(venda, linhas);
    }

    /** Gera o comprovante da venda com identificação do operador. */
    public String gerarTextoCupom(Venda venda, List<ItemCupomRow> itens, String operador) {
        StringBuilder texto = new StringBuilder();
        String separador = "-".repeat(LARGURA);
        texto.append("NEXO SYSTEM - COMERCIO E VAREJO LTDA\n")
                .append("Rua Exemplo, 123\n")
                .append("CNPJ: 00.000.000/0001-00\n")
                .append(separador).append('\n')
                .append(centralizar("COMPROVANTE NAO FISCAL")).append('\n')
                .append(centralizar("*** SEM VALIDADE FISCAL ***")).append('\n')
                .append(separador).append('\n')
                .append("COD  |DESC          | QTD|UN| VL UN R$ |(VL TR R$)| VL ITEM R$\n")
                .append(separador).append('\n');
        for (ItemCupomRow item : itens) {
            String codigo = codigoCurto(item.codigo());
            String quantidade = formatarQuantidade(item.quantidade(), item.unitario());
            String total = decimal(item.subtotal());
            String prefixo = item.numero() + " " + codigo + " ";
            int larguraDescricao = Math.max(1, LARGURA - prefixo.length() - quantidade.length() - total.length() - 2);
            String linha = prefixo + String.format(Locale.ROOT, "%-" + larguraDescricao + "s",
                    truncar(item.descricao(), larguraDescricao)) + " " + quantidade;
            texto.append(alinharEsquerdaDireita(linha, total)).append('\n');
        }
        texto.append(separador).append('\n')
                .append(alinharEsquerdaDireita("TOTAL PRODUTOS R$", decimal(venda.getValorTotal()))).append('\n')
                .append(alinharEsquerdaDireita("TOTAL CUPOM R$", decimal(venda.getValorTotal()))).append('\n')
                .append(alinharEsquerdaDireita(normalizarPagamento(venda.getFormaPagamento()),
                        decimal(venda.getValorPago()))).append('\n');
        texto.append("Operador: ").append(truncar(operador, LARGURA - 10)).append('\n');
        if (venda.getTroco() != null && venda.getTroco().signum() > 0) {
            texto.append(alinharEsquerdaDireita("TROCO R$", decimal(venda.getTroco()))).append('\n');
        }
        return texto.toString();
    }

    /** Gera o fechamento do caixa em 48 colunas. */
    public String gerarTextoFechamentoCaixa(ResumoFechamento resumo, String operador) {
        StringBuilder texto = new StringBuilder();
        texto.append("NEXO SYSTEM - COMERCIO E VAREJO LTDA\n")
                .append("Rua Exemplo, 123\n")
                .append("Cidade/UF\n")
                .append("CNPJ: 00.000.000/0001-00\n")
                .append("-".repeat(LARGURA)).append('\n')
                .append(centralizar(String.format(Locale.ROOT, "FECHAMENTO DE CAIXA - TURNO #%03d", resumo.caixaId()))).append('\n')
                .append(centralizar("*** CONFERENCIA INTERNA ***")).append('\n')
                .append("ABERTURA: ").append(DATA_HORA.format(resumo.dataAbertura())).append('\n')
                .append("FECHAMENTO: ").append(DATA_HORA.format(resumo.dataFechamento())).append('\n')
                .append(alinharEsquerdaDireita("FUNDO INICIAL", moeda(resumo.fundoInicial()))).append('\n')
                .append(alinharEsquerdaDireita("VENDAS EM DINHEIRO", moeda(resumo.totalVendas()))).append('\n')
                .append("VENDAS CONCLUIDAS: ").append(resumo.quantidadeVendas()).append('\n')
                .append(alinharEsquerdaDireita("SUPRIMENTOS", moeda(resumo.totalSuprimentos()))).append('\n')
                .append(alinharEsquerdaDireita("SANGRIAS", moeda(resumo.totalSangrias()))).append('\n')
                .append(alinharEsquerdaDireita("SALDO PREVISTO", moeda(resumo.saldoFinal()))).append('\n');
        if (resumo.valorContado() != null) {
            texto.append(alinharEsquerdaDireita("VALOR CONTADO", moeda(resumo.valorContado()))).append('\n')
                 .append(alinharEsquerdaDireita("DIFERENCA", moeda(resumo.diferenca()))).append('\n');
        }
        texto.append("-".repeat(LARGURA)).append('\n')
                .append("MOVIMENTACOES MANUAIS\n");
        for (MovimentacaoCaixa movimento : resumo.movimentacoes()) {
            texto.append(DATA_HORA.format(movimento.getDataHora())).append('\n')
                    .append(alinharEsquerdaDireita(movimento.getTipo(), moeda(movimento.getValor()))).append('\n');
            texto.append("  ").append(truncar(movimento.getObservacao(), LARGURA - 2)).append('\n');
        }
        texto.append("-".repeat(LARGURA)).append('\n')
                .append("Operador: ").append(truncar(operador, LARGURA - 10)).append('\n')
                .append("Assinatura: ").append("_".repeat(LARGURA - 12)).append('\n');
        return texto.toString();
    }

    /** Salva o comprovante de venda em UTF-8. */
    public Path salvarArquivoCupom(Long vendaId, String conteudoCupom) throws IOException {
        Path pasta = Paths.get("cupons");
        Files.createDirectories(pasta);
        Path arquivo = pasta.resolve(String.format(Locale.ROOT, "cupom_%06d.txt", vendaId));
        Files.writeString(arquivo, conteudoCupom, StandardCharsets.UTF_8);
        return arquivo.toAbsolutePath();
    }

    /** Salva o relatório de fechamento em UTF-8. */
    public Path salvarArquivoFechamento(Long caixaId, String conteudo) throws IOException {
        Path pasta = Paths.get("cupons");
        Files.createDirectories(pasta);
        Path arquivo = pasta.resolve(String.format(Locale.ROOT, "fechamento_caixa_%06d.txt", caixaId));
        Files.writeString(arquivo, conteudo, StandardCharsets.UTF_8);
        return arquivo.toAbsolutePath();
    }

    private String centralizar(String texto) {
        String conteudo = truncar(texto, LARGURA);
        return conteudo.length() >= LARGURA ? conteudo : " ".repeat((LARGURA - conteudo.length()) / 2) + conteudo;
    }

    private String alinharEsquerdaDireita(String esquerda, String direita) {
        String valor = truncar(direita, LARGURA - 1);
        String rotulo = truncar(esquerda, LARGURA - valor.length() - 1);
        return rotulo + " ".repeat(Math.max(1, LARGURA - rotulo.length() - valor.length())) + valor;
    }

    private String formatarQuantidade(BigDecimal quantidade, BigDecimal unitario) {
        BigDecimal qtd = quantidade == null ? BigDecimal.ZERO : quantidade;
        if (qtd.compareTo(BigDecimal.ONE) == 0) return "1un";
        String unidade = qtd.stripTrailingZeros().scale() > 0 ? "kgX" : "unX";
        return decimal(qtd) + unidade + decimal(unitario);
    }

    private String codigoCurto(String codigo) {
        String digitos = codigo == null ? "" : codigo.replaceAll("\\D", "");
        return digitos.length() <= 6 ? String.format(Locale.ROOT, "%6s", digitos).replace(' ', '0')
                : digitos.substring(digitos.length() - 6);
    }

    private String normalizarPagamento(String forma) {
        if (forma == null) return "PAGAMENTO";
        return switch (forma.toUpperCase(Locale.ROOT)) {
            case "PIX", "P.I.X" -> "P.I.X";
            case "CARTÃO DE DÉBITO", "CARTAO DE DEBITO", "DEBITO" -> "CARTAO DEBITO";
            case "CARTÃO DE CRÉDITO", "CARTAO DE CREDITO", "CREDITO" -> "CARTAO CREDITO";
            default -> forma.toUpperCase(Locale.ROOT);
        };
    }

    private String decimal(BigDecimal valor) {
        NumberFormat numeroPtBr = NumberFormat.getNumberInstance(Locale.of("pt", "BR"));
        numeroPtBr.setMinimumFractionDigits(2);
        numeroPtBr.setMaximumFractionDigits(2);
        return numeroPtBr.format(valor == null ? BigDecimal.ZERO : valor.setScale(2, RoundingMode.HALF_UP));
    }

    private String moeda(BigDecimal valor) {
        return "R$ " + decimal(valor);
    }

    private String truncar(String texto, int limite) {
        if (texto == null) return "";
        String normalizado = texto.replaceAll("\\s+", " ").trim();
        return normalizado.length() <= limite ? normalizado : normalizado.substring(0, Math.max(0, limite));
    }

}
