package br.com.nexo.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import br.com.nexo.system.domain.Caixa;
import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Venda;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.ui.PdvController.ItemCupomRow;

@SpringBootTest
@ActiveProfiles("test")
class VendaServiceIntegrationTest {
    private static final String DATABASE_TESTE = "nexo_db_test";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CaixaService caixaService;

    @Autowired
    private VendaService vendaService;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private VendaRepository vendaRepository;

    @BeforeEach
    void limparBancoDeTeste() {
        assertEquals(DATABASE_TESTE, jdbcTemplate.queryForObject("SELECT current_database()", String.class),
                "Os testes integrados só podem limpar o banco nexo_db_test.");
        jdbcTemplate.execute("TRUNCATE TABLE public.itens_venda, public.vendas, "
                + "public.movimentacoes_caixa, public.caixa, public.produtos, public.usuarios "
                + "RESTART IDENTITY CASCADE");
    }

    @Test
    void associaVendaAoCaixaAbertoEDaBaixaExataNoEstoque() {
        Caixa caixa = caixaService.abrirCaixa(new BigDecimal("50.00"));
        Produto produto = criarProduto("7890000000011", "Produto de teste", "10.00", "8.000");

        Venda venda = registrarVenda(produto, "2.000", "DINHEIRO", "20.00", null);

        Long caixaIdPersistido = jdbcTemplate.queryForObject(
                "SELECT caixa_id FROM public.vendas WHERE id = ?", Long.class, venda.getId());
        assertEquals(caixa.getId(), caixaIdPersistido);
        assertEquals(new BigDecimal("6.000"), produtoRepository.findById(produto.getId()).orElseThrow()
                .getEstoqueAtual());
    }

    @Test
    void reverteVendaEEstoqueQuandoBancoRejeitaGravacaoDaVenda() {
        caixaService.abrirCaixa(new BigDecimal("100.00"));
        Produto produto = criarProduto("7890000000012", "Produto com falha", "8.00", "10.000");

        assertThrows(RuntimeException.class, () -> registrarVenda(produto, "1.000", "DINHEIRO", "8.00",
                "123456789012345678901"));

        assertEquals(0, vendaRepository.count());
        assertEquals(new BigDecimal("10.000"), produtoRepository.findById(produto.getId()).orElseThrow()
                .getEstoqueAtual());
    }

    @Test
    void saldoDeFechamentoSomaDinheiroEMovimentacoesMasIgnoraPix() {
        Caixa caixa = caixaService.abrirCaixa(new BigDecimal("100.00"));
        caixaService.registrarMovimentacao("SUPRIMENTO", new BigDecimal("20.00"), "Fundo adicional");
        caixaService.registrarMovimentacao("SANGRIA", new BigDecimal("5.00"), "Retirada");
        Produto produto = criarProduto("7890000000013", "Produto para pagamento", "10.00", "10.000");

        registrarVenda(produto, "1.000", "DINHEIRO", "10.00", null);
        registrarVenda(produto, "2.000", "PIX", "20.00", null);

        BigDecimal vendasEmDinheiro = vendaRepository.somarVendasEmDinheiroDoCaixa(caixa.getId());
        int quantidadeVendas = vendaRepository.contarVendasDoCaixa(caixa.getId());
        CaixaService.ResumoFechamento fechamento = caixaService.preverFechamento(vendasEmDinheiro,
                quantidadeVendas);

        assertEquals(new BigDecimal("10.00"), vendasEmDinheiro);
        assertEquals(2, fechamento.quantidadeVendas());
        assertEquals(new BigDecimal("125.00"), fechamento.saldoFinal());
    }

    private Produto criarProduto(String codigo, String descricao, String preco, String estoque) {
        Produto produto = new Produto();
        produto.setCodigoBarras(codigo);
        produto.setDescricao(descricao);
        produto.setPrecoVenda(new BigDecimal(preco));
        produto.setEstoqueAtual(new BigDecimal(estoque));
        produto.setPesavel(false);
        produto.setAtivo(true);
        return produtoRepository.saveAndFlush(produto);
    }

    private Venda registrarVenda(Produto produto, String quantidade, String formaPagamento, String valorPago,
            String cpf) {
        BigDecimal qtd = new BigDecimal(quantidade);
        BigDecimal preco = produto.getPrecoVenda();
        BigDecimal subtotal = qtd.multiply(preco).setScale(2);
        ItemCupomRow linha = new ItemCupomRow(1, produto.getId(), produto.getCodigoBarras(), produto.getDescricao(),
                qtd, preco, subtotal);
        return vendaService.finalizarVenda(java.util.List.of(linha), new BigDecimal(valorPago), formaPagamento, cpf);
    }
}
