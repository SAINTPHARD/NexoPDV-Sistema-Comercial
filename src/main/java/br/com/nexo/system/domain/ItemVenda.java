package br.com.nexo.system.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Linha de produto pertencente a uma venda. */
@Entity // Entidade JPA que representa uma linha da tabela itens_venda.
@Table(name = "itens_venda")
public class ItemVenda {

    // Chave primária BIGSERIAL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Relacionamento obrigatório com o cabeçalho da venda.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venda_id", nullable = false)
    private Venda venda;

    // Relacionamento obrigatório com o produto vendido.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    // Quantidade com três casas decimais, conforme NUMERIC(10,3) da V1.
    @Column(name = "quantidade", nullable = false, precision = 10, scale = 3)
    private BigDecimal quantidade;

    // Preço monetário capturado no momento da venda.
    @Column(name = "preco_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal precoUnitario;

    // Subtotal monetário desta linha.
    @Column(name = "subtotal", nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    // Campo existente na V1; novas linhas começam não canceladas.
    @Column(name = "codigo_barras_snapshot", length = 50)
    private String codigoBarrasSnapshot;
    @Column(name = "descricao_snapshot", length = 150)
    private String descricaoSnapshot;

    @Column(name = "cancelado", nullable = false)
    private Boolean cancelado = false;

    public ItemVenda() {
        // Construtor exigido pelo JPA.
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Venda getVenda() { return venda; }
    public void setVenda(Venda venda) { this.venda = venda; }
    public Produto getProduto() { return produto; }
    public void setProduto(Produto produto) { this.produto = produto; }
    public BigDecimal getQuantidade() { return quantidade; }
    public void setQuantidade(BigDecimal quantidade) { this.quantidade = quantidade; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public void setPrecoUnitario(BigDecimal precoUnitario) { this.precoUnitario = precoUnitario; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public Boolean getCancelado() { return cancelado; }
    public void setCancelado(Boolean cancelado) { this.cancelado = cancelado; }
    public String getCodigoBarrasSnapshot() { return codigoBarrasSnapshot; }
    public String getDescricaoSnapshot() { return descricaoSnapshot; }
    public void registrarProduto(Produto produto) {
        codigoBarrasSnapshot = produto.getCodigoBarras();
        descricaoSnapshot = produto.getDescricao();
    }
}
