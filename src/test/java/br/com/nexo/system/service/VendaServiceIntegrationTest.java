package br.com.nexo.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.crypto.password.PasswordEncoder;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.repository.UsuarioRepository;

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
import br.com.nexo.system.dto.ItemCupomRow;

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
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private AuthService authService;
    @Autowired private PasswordEncoder passwordEncoder;
    private Usuario operador;

    @BeforeEach
    void limparBancoDeTeste() {
        assertEquals(DATABASE_TESTE, jdbcTemplate.queryForObject("SELECT current_database()", String.class),
                "Os testes integrados só podem limpar o banco nexo_db_test.");
        jdbcTemplate.execute("TRUNCATE TABLE public.itens_venda, public.vendas, "
                + "public.movimentacoes_caixa, public.caixa, public.produtos, public.usuarios "
                + "RESTART IDENTITY CASCADE");
        operador = new Usuario();
        operador.setLogin("operador-integracao");
        operador.setNome("Operador de integração");
        operador.setPerfil("OPERADOR");
        operador.definirSenha("senha-exclusiva-de-teste", passwordEncoder);
        operador = usuarioRepository.saveAndFlush(operador);
        assertTrue(authService.autenticar(operador.getLogin(), "senha-exclusiva-de-teste"));
    }

    @AfterEach
    void logout() { authService.logout(); }

    @Test
    void associaVendaAoCaixaAbertoEDaBaixaExataNoEstoque() {
        Caixa caixa = caixaService.abrirCaixa(new BigDecimal("50.00"));
        Produto produto = criarProduto("7890000000011", "Produto de teste", "10.00", "8.000");

        Venda venda = registrarVenda(produto, "2.000", "DINHEIRO", "20.00", null);

        Long caixaIdPersistido = jdbcTemplate.queryForObject(
                "SELECT caixa_id FROM public.vendas WHERE id = ?", Long.class, venda.getId());
        assertEquals(caixa.getId(), caixaIdPersistido);
        assertEquals(operador.getId(), venda.getOperadorId());
        assertEquals("Operador de integração", venda.getOperadorNome());
        assertEquals("Produto de teste", venda.getItens().getFirst().getDescricaoSnapshot());
        assertEquals(new BigDecimal("6.000"), produtoRepository.findById(produto.getId()).orElseThrow()
                .getEstoqueAtual());
    }

    @Test
    void reverteVendaEEstoqueQuandoSegundaLinhaFalha() {
        caixaService.abrirCaixa(new BigDecimal("100.00"));
        Produto produto = criarProduto("7890000000012", "Produto com falha", "8.00", "10.000");
        Produto semEstoque = criarProduto("7890000000014", "Sem estoque", "1.00", "0.000");
        var primeira = new ItemCupomRow(1, produto.getId(), produto.getCodigoBarras(), produto.getDescricao(),
                BigDecimal.ONE, new BigDecimal("8.00"), new BigDecimal("8.00"));
        var segunda = new ItemCupomRow(2, semEstoque.getId(), semEstoque.getCodigoBarras(), semEstoque.getDescricao(),
                BigDecimal.ONE, new BigDecimal("1.00"), new BigDecimal("1.00"));

        assertThrows(IllegalStateException.class, () -> vendaService.finalizarVenda(
                java.util.List.of(primeira, segunda), new BigDecimal("9.00"), "DINHEIRO", null));
        assertEquals(0, vendaRepository.count());
        assertEquals(new BigDecimal("10.000"), produtoRepository.findById(produto.getId()).orElseThrow().getEstoqueAtual());
    }

    @Test
    void rejeitaDocumentoInvalidoSemAlterarEstoque() {
        caixaService.abrirCaixa(new BigDecimal("100.00"));
        Produto produto = criarProduto("7890000000012", "Produto", "8.00", "10.000");
        assertThrows(IllegalArgumentException.class, () -> registrarVenda(produto, "1.000", "DINHEIRO", "8.00", "123456789012345678901"));
        assertEquals(0, vendaRepository.count());
        assertEquals(new BigDecimal("10.000"), produtoRepository.findById(produto.getId()).orElseThrow().getEstoqueAtual());
    }

    @Test
    void rejeitaSubtotalForjadoPagamentoInvalidoETrocoEmPix() {
        caixaService.abrirCaixa(new BigDecimal("100.00"));
        Produto produto = criarProduto("7890000000015", "Produto", "10.00", "2.000");
        var linha = new ItemCupomRow(1, produto.getId(), produto.getCodigoBarras(), produto.getDescricao(),
                BigDecimal.ONE, new BigDecimal("10.00"), new BigDecimal("1.00"));
        assertThrows(IllegalArgumentException.class, () -> vendaService.finalizarVenda(java.util.List.of(linha),
                new BigDecimal("1.00"), "DINHEIRO", null));
        assertThrows(IllegalArgumentException.class, () -> registrarVenda(produto, "1.000", "PIX", "20.00", null));
        assertThrows(IllegalArgumentException.class, () -> registrarVenda(produto, "1.000", "INVALIDO", "10.00", null));
        assertEquals(new BigDecimal("2.000"), produtoRepository.findById(produto.getId()).orElseThrow().getEstoqueAtual());
        assertEquals(0, vendaRepository.count());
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
        CaixaService.ResumoFechamento fechamento = caixaService.preverFechamento();

        assertEquals(new BigDecimal("10.00"), vendasEmDinheiro);
        assertEquals(2, fechamento.quantidadeVendas());
        assertEquals(quantidadeVendas, fechamento.quantidadeVendas());
        assertEquals(new BigDecimal("125.00"), fechamento.saldoFinal());
        var encerrado = caixaService.fecharCaixa(fechamento, new BigDecimal("123.00"));
        assertEquals(new BigDecimal("123.00"), encerrado.valorContado());
        assertEquals(new BigDecimal("-2.00"), encerrado.diferenca());
        assertTrue(caixaService.buscarCaixaAberto().isEmpty());
        assertNotNull(jdbcTemplate.queryForObject("SELECT operador_fechamento_id FROM public.caixa WHERE id=?", Long.class, caixa.getId()));
        assertEquals(new BigDecimal("123.00"), jdbcTemplate.queryForObject("SELECT valor_contado FROM public.caixa WHERE id=?", BigDecimal.class, caixa.getId()));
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
