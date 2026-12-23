package br.com.nexo.system.web;

import br.com.nexo.system.domain.Produto;
import br.com.nexo.system.domain.Usuario;
import br.com.nexo.system.dto.FinalizacaoVenda;
import br.com.nexo.system.dto.ItemCupomRow;
import br.com.nexo.system.dto.VendaConfirmada;
import br.com.nexo.system.repository.ProdutoRepository;
import br.com.nexo.system.repository.UsuarioRepository;
import br.com.nexo.system.repository.VendaRepository;
import br.com.nexo.system.service.AuthService;
import br.com.nexo.system.service.CaixaService;
import br.com.nexo.system.service.RegrasItemVenda;
import br.com.nexo.system.service.VendaService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class FinalizacaoVendaWebIntegrationTest {
    @Autowired VendaService vendas;
    @Autowired CaixaService caixas;
    @Autowired AuthService auth;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired VendaRepository repositorio;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    Usuario operador;
    Long caixa;

    @BeforeEach void preparar() {
        assertEquals("nexo_db_test", jdbc.queryForObject("SELECT current_database()", String.class));
        jdbc.execute("TRUNCATE TABLE public.itens_venda, public.vendas, public.movimentacoes_caixa, public.caixa, public.produtos, public.usuarios RESTART IDENTITY CASCADE");
        auth.logout();
        operador = usuario("operador-web");
        caixa = caixas.abrirCaixa(new BigDecimal("50.00"), operador.getId()).getId();
    }

    @Test void dinheiroCalculaTrocoReutilizaChaveERecuperaAposFechamento() {
        Produto p = produto("10.00", "5.000");
        var linhas = List.of(linha(p,"2"));
        var dados = dados("DINHEIRO","30.00");
        var venda = vendas.finalizarVendaWeb(linhas,dados,operador.getId());
        assertEquals(new BigDecimal("20.00"), venda.valorTotal());
        assertEquals(new BigDecimal("10.00"), venda.troco());
        assertEquals(operador.getId(),venda.operadorId());
        assertEquals(caixa,venda.caixaId());
        assertEquals(new BigDecimal("3.000"),estoque(p));
        assertEquals(venda,vendas.finalizarVendaWeb(linhas,dados,operador.getId()));
        assertEquals(1L,repositorio.count());
        assertEquals(new BigDecimal("3.000"),estoque(p));
        jdbc.update("UPDATE public.caixa SET status='FECHADO' WHERE id=?",caixa);
        assertEquals(venda,vendas.consultarConfirmacao(dados.chave(),operador.getId()).orElseThrow());
        assertEquals(venda,vendas.finalizarVendaWeb(linhas,dados,operador.getId()));
        assertNull(auth.getUsuarioLogado());
    }

    @Test void pixDebitoECreditoExigemValorExatoETrocoZero() {
        Produto p = produto("5.99","5.000");
        var linhas=List.of(linha(p,"0.500"));
        for (String forma:List.of("PIX","DEBITO","CREDITO")) {
            var v=vendas.finalizarVendaWeb(linhas,dados(forma,"3.00"),operador.getId());
            assertEquals(new BigDecimal("3.00"),v.valorTotal());
            assertEquals(new BigDecimal("0.00"),v.troco());
        }
        assertEquals(3L,repositorio.count());
        assertEquals(new BigDecimal("3.500"),estoque(p));
        assertEquals(0,BigDecimal.ZERO.compareTo(repositorio.somarVendasEmDinheiroDoCaixa(caixa)));
    }

    @Test void rollbackDeEstoqueEItensQuandoPagamentoOuSegundaLinhaFalha() {
        Produto p=produto("10.00","2.000");
        Produto q=produto("2.00","1.000");
        var linhas=List.of(linha(p,"1"),linha(q,"1"));
        assertThrows(IllegalArgumentException.class,()->vendas.finalizarVendaWeb(linhas,dados("DINHEIRO","5.00"),operador.getId()));
        assertThrows(IllegalArgumentException.class,()->vendas.finalizarVendaWeb(linhas,dados("PIX","13.00"),operador.getId()));
        jdbc.update("UPDATE public.produtos SET estoque_atual=0 WHERE id=?",q.getId());
        assertThrows(IllegalStateException.class,()->vendas.finalizarVendaWeb(linhas,dados("DINHEIRO","12.00"),operador.getId()));
        assertEquals(0L,repositorio.count());
        assertEquals(0L,jdbc.queryForObject("SELECT count(*) FROM itens_venda",Long.class));
        assertEquals(new BigDecimal("2.000"),estoque(p));
        assertEquals(new BigDecimal("0.000"),estoque(q));
    }

    @Test void rejeitaPrecoAlteradoTurnoDiferenteERecebimentoNaoConfirmado() {
        Produto p=produto("2.50","4.000");
        var linhas=List.of(linha(p,"1"));
        var chave=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,()->vendas.finalizarVendaWeb(linhas,new FinalizacaoVenda(chave,caixa,1L,"PIX",new BigDecimal("2.50"),false),operador.getId()));
        assertThrows(IllegalStateException.class,()->vendas.finalizarVendaWeb(linhas,new FinalizacaoVenda(chave,caixa+1,1L,"PIX",new BigDecimal("2.50"),true),operador.getId()));
        jdbc.update("UPDATE public.produtos SET preco_venda=3.00 WHERE id=?",p.getId());
        assertThrows(IllegalStateException.class,()->vendas.finalizarVendaWeb(linhas,dados("PIX","2.50"),operador.getId()));
        assertEquals(0L,repositorio.count()); assertEquals(new BigDecimal("4.000"),estoque(p));
    }

    @Test void chaveComDadosDiferentesNaoCriaOutraVendaNemVazaConfirmacao() {
        Produto p=produto("10.00","3.000");
        var linhas=List.of(linha(p,"1"));
        var dados=dados("PIX","10.00");
        vendas.finalizarVendaWeb(linhas,dados,operador.getId());
        var outra=new FinalizacaoVenda(dados.chave(),caixa,1L,"DINHEIRO",new BigDecimal("20.00"),true);
        assertThrows(IllegalStateException.class,()->vendas.finalizarVendaWeb(linhas,outra,operador.getId()));
        assertTrue(vendas.consultarConfirmacao(dados.chave(),usuario("outro-operador").getId()).isEmpty());
        assertEquals(1L,repositorio.count()); assertEquals(new BigDecimal("2.000"),estoque(p));
    }

    @Test void duasRequisicoesComMesmaChaveCriamUmaVenda() throws Exception {
        Produto p=produto("10.00","2.000");
        var linhas=List.of(linha(p,"1"));
        var dados=dados("DINHEIRO","20.00");
        CountDownLatch inicio=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)){
            Callable<VendaConfirmada> chamada=()->{inicio.await();return vendas.finalizarVendaWeb(linhas,dados,operador.getId());};
            var a=pool.submit(chamada);var b=pool.submit(chamada);inicio.countDown();
            assertEquals(a.get(10,TimeUnit.SECONDS).id(),b.get(10,TimeUnit.SECONDS).id());
        }
        assertEquals(1L,repositorio.count()); assertEquals(new BigDecimal("1.000"),estoque(p));
    }

    @Test void doisCarrinhosDisputandoUltimaUnidadeNaoDeixamEstoqueNegativo() throws Exception {
        Produto p=produto("10.00","1.000");
        var linhas=List.of(linha(p,"1"));
        CountDownLatch inicio=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)){
            Callable<Boolean> chamada=()->{inicio.await();try {vendas.finalizarVendaWeb(linhas,dados("PIX","10.00"),operador.getId());return true;}
              catch(IllegalStateException e){assertTrue(e.getMessage().contains("Estoque insuficiente"));return false;}};
            var a=pool.submit(chamada);var b=pool.submit(chamada);inicio.countDown();
            assertEquals(1,(a.get(10,TimeUnit.SECONDS)?1:0)+(b.get(10,TimeUnit.SECONDS)?1:0));
        }
        assertEquals(1L,repositorio.count()); assertEquals(new BigDecimal("0.000"),estoque(p));
    }

    private FinalizacaoVenda dados(String forma,String valor) {
        return new FinalizacaoVenda(UUID.randomUUID(),caixa,1L,forma,new BigDecimal(valor),true);
    }
    private ItemCupomRow linha(Produto p,String qtd) {return RegrasItemVenda.criarLinha(1,p,new BigDecimal(qtd),List.of());}
    private Usuario usuario(String login) {
        Usuario u=new Usuario();u.setLogin(login);u.setNome(login);u.setPerfil("OPERADOR");
        u.definirSenha("senha-exclusiva-de-teste",encoder);return usuarios.saveAndFlush(u);
    }
    private Produto produto(String preco,String estoque) {
        Produto p=new Produto();p.setDescricao("Produto de teste");p.setCodigoBarras(UUID.randomUUID().toString());
        p.setPrecoVenda(new BigDecimal(preco));p.setEstoqueAtual(new BigDecimal(estoque));return produtos.saveAndFlush(p);
    }
    private BigDecimal estoque(Produto p){return produtos.findById(p.getId()).orElseThrow().getEstoqueAtual();}
}
