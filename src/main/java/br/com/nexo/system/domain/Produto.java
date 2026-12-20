package br.com.nexo.system.domain;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity // Faz o Hibernate tratar esta classe como entidade persistente.
@Table(name = "produtos") // Nome exato da tabela definida na migration V1.
public class Produto {

    // Chave primária BIGSERIAL gerada pelo PostgreSQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @jakarta.persistence.Version
    @Column(name = "versao", nullable = false)
    private Long versao;

    // O schema permite código de barras nulo, mas mantém a unicidade dos códigos informados.
    @Column(name = "codigo_barras", unique = true)
    private String codigoBarras;

    // Descrição obrigatória do produto, limitada pelo VARCHAR(150) do banco.
    @Column(name = "descricao", nullable = false, length = 150)
    private String descricao;

    // Valor monetário NUMERIC(10,2) usado no cálculo dos itens da venda.
    @Column(name = "preco_venda", nullable = false, precision = 10, scale = 2)
    private BigDecimal precoVenda;

    // Estoque permite três casas decimais para produtos pesáveis.
    @Column(name = "estoque_atual", nullable = false, precision = 10, scale = 3)
    private BigDecimal estoqueAtual;

    // Indica se o produto é vendido por peso.
    @Column(name = "pesavel", nullable = false)
    private Boolean pesavel = false;

    // Produtos inativos não aparecem na busca do PDV.
    @Column(name = "ativo", nullable = false)
    private Boolean ativo = true;

    // Getters e setters explícitos dispensam geradores de código externos.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCodigoBarras() { return codigoBarras; }
    public void setCodigoBarras(String codigoBarras) { this.codigoBarras = codigoBarras; }

    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }

    public BigDecimal getPrecoVenda() { return precoVenda; }
    public void setPrecoVenda(BigDecimal precoVenda) { this.precoVenda = precoVenda; }

    public BigDecimal getEstoqueAtual() { return estoqueAtual; }
    public void setEstoqueAtual(BigDecimal estoqueAtual) { this.estoqueAtual = estoqueAtual; }

    public Boolean getPesavel() { return pesavel; }
    public void setPesavel(Boolean pesavel) { this.pesavel = pesavel; }

    public Boolean getAtivo() { return ativo; }
    public void setAtivo(Boolean ativo) { this.ativo = ativo; }
}
