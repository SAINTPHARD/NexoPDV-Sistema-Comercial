package br.com.nexo.system.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/** Cabeçalho JPA correspondente a uma linha da tabela vendas. */
@Entity // Marca a classe como entidade persistente do Hibernate.
@Table(name = "vendas") // Usa o nome exato definido na migration V1.
public class Venda {

    // Chave BIGSERIAL gerada pelo PostgreSQL.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Timestamp local preenchido no momento em que a venda é finalizada.
    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora = LocalDateTime.now();

    // Total monetário NUMERIC(10,2) da venda.
    @Column(name = "valor_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTotal;

    // Valor recebido, coluna adicionada pela migration V2.
    @Column(name = "valor_pago", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorPago;

    // Troco calculado como valor recebido menos valor total, coluna da V2.
    @Column(name = "troco", nullable = false, precision = 10, scale = 2)
    private BigDecimal troco = BigDecimal.ZERO;

    // Forma de pagamento armazenada em VARCHAR(30) conforme a V1.
    @Column(name = "forma_pagamento", nullable = false, length = 30)
    private String formaPagamento;

    // Documento do consumidor é opcional e foi adicionado pela V2.
    @Column(name = "cpf_cliente", length = 20)
    private String cpfCliente;

    // Identificador do caixa; fica nulo enquanto a tela de abertura de caixa não existe.
    @Column(name = "caixa_id")
    private Long caixaId;

    // Flag de sincronização criada pela V1 e iniciada em falso.
    @Column(name = "sincronizado_nuvem", nullable = false)
    private Boolean sincronizadoNuvem = false;

    // Estado textual definido pela regra do fluxo de finalização.
    @Column(name = "status", nullable = false, length = 20)
    private String status = "CONCLUIDA";

    @Column(name = "cancelamento_motivo", length = 500)
    private String cancelamentoMotivo;
    @Column(name = "cancelada_em")
    private LocalDateTime canceladaEm;
    @Column(name = "cancelada_por_id")
    private Long canceladaPorId;

    // Relacionamento um-para-muitos; a cascata grava os itens junto ao cabeçalho.
    @OneToMany(mappedBy = "venda", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ItemVenda> itens = new ArrayList<>();

    @Column(name = "operador_id")
    private Long operadorId;
    @Column(name = "operador_nome", length = 120)
    private String operadorNome;

    @Column(name = "chave_finalizacao", updatable = false)
    private UUID chaveFinalizacao;
    @Column(name = "versao_carrinho", updatable = false)
    private Long versaoCarrinho;

    // Construtor público exigido pelo JPA.
    public Venda() { }

    // Liga os dois lados do relacionamento para o cascade persistir o item corretamente.
    public void adicionarItem(ItemVenda item) {
        if (item == null) {
            throw new IllegalArgumentException("O item da venda é obrigatório.");
        }
        itens.add(item);
        item.setVenda(this);
    }

    // Getters e setters explícitos mantêm o acesso sem geradores de código.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public LocalDateTime getDataHora() { return dataHora; }
    public void setDataHora(LocalDateTime dataHora) { this.dataHora = dataHora; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public void setValorTotal(BigDecimal valorTotal) { this.valorTotal = valorTotal; }
    public BigDecimal getValorPago() { return valorPago; }
    public void setValorPago(BigDecimal valorPago) { this.valorPago = valorPago; }
    public BigDecimal getTroco() { return troco; }
    public void setTroco(BigDecimal troco) { this.troco = troco; }
    public String getFormaPagamento() { return formaPagamento; }
    public void setFormaPagamento(String formaPagamento) { this.formaPagamento = formaPagamento; }
    public String getCpfCliente() { return cpfCliente; }
    public void setCpfCliente(String cpfCliente) { this.cpfCliente = cpfCliente; }
    public Long getCaixaId() { return caixaId; }
    public void setCaixaId(Long caixaId) { this.caixaId = caixaId; }
    public Boolean getSincronizadoNuvem() { return sincronizadoNuvem; }
    public void setSincronizadoNuvem(Boolean sincronizadoNuvem) { this.sincronizadoNuvem = sincronizadoNuvem; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCancelamentoMotivo() { return cancelamentoMotivo; }
    public LocalDateTime getCanceladaEm() { return canceladaEm; }
    public Long getCanceladaPorId() { return canceladaPorId; }
    public void cancelar(String motivo, LocalDateTime dataHora, Long operadorId) {
        status = "CANCELADA";
        cancelamentoMotivo = motivo;
        canceladaEm = dataHora;
        canceladaPorId = operadorId;
    }
    public List<ItemVenda> getItens() { return itens; }

    // Reconstitui a relação bidirecional quando uma lista de itens é atribuída ao objeto.
    public void setItens(List<ItemVenda> itens) {
        this.itens.clear();
        if (itens != null) {
            itens.forEach(this::adicionarItem);
        }
    }
    public UUID getChaveFinalizacao() { return chaveFinalizacao; }
    public Long getVersaoCarrinho() { return versaoCarrinho; }
    public void registrarFinalizacaoWeb(UUID chave, Long versao) {
        this.chaveFinalizacao = chave;
        this.versaoCarrinho = versao;
    }
    public Long getOperadorId() { return operadorId; }
    public String getOperadorNome() { return operadorNome; }
    public void registrarOperador(Usuario usuario) {
        this.operadorId = usuario.getId();
        this.operadorNome = usuario.getNome();
    }
}
