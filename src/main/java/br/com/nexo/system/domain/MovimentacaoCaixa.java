package br.com.nexo.system.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column; // Mapeia colunas SQL.
import jakarta.persistence.Entity; // Marca a entidade JPA.
import jakarta.persistence.FetchType; // Define o carregamento da relação.
import jakarta.persistence.GeneratedValue; // Gera identificadores.
import jakarta.persistence.GenerationType; // Define a estratégia de ID.
import jakarta.persistence.Id; // Marca a chave primária.
import jakarta.persistence.JoinColumn; // Configura a chave estrangeira.
import jakarta.persistence.ManyToOne; // Mapeia a relação com caixa.
import jakarta.persistence.Table; // Define a tabela associada.

@Entity // Registra a movimentação no contexto JPA.
@Table(name = "movimentacoes_caixa", schema = "public") // Mapeia a tabela de movimentações.
public class MovimentacaoCaixa { // Representa uma entrada ou saída do turno.
    @Id // Marca a chave primária.
    @GeneratedValue(strategy = GenerationType.IDENTITY) // Usa BIGSERIAL do PostgreSQL.
    private Long id; // Guarda o identificador da movimentação.
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // Liga a movimentação ao turno.
    @JoinColumn(name = "caixa_id", nullable = false) // Mapeia a chave estrangeira.
    private Caixa caixa; // Guarda o caixa relacionado.
    @Column(name = "tipo", nullable = false, length = 20) // Mapeia o tipo da operação.
    private String tipo; // Guarda SANGRIA ou SUPRIMENTO.
    @Column(name = "valor", nullable = false, precision = 12, scale = 2) // Mapeia o valor financeiro.
    private BigDecimal valor; // Guarda o valor da movimentação.
    @Column(name = "observacao", columnDefinition = "TEXT") // Mapeia a observação livre.
    private String observacao; // Guarda o motivo informado.
    @Column(name = "data_hora", nullable = false) // Mapeia o horário da operação.
    private LocalDateTime dataHora; // Guarda o horário da movimentação.
    @Column(name = "chave_operacao")
    private UUID chaveOperacao;
    public UUID getChaveOperacao() { return chaveOperacao; }
    public void setChaveOperacao(UUID chave) { chaveOperacao = chave; }

    public MovimentacaoCaixa() { } // Fornece construtor exigido pelo JPA.
    public Long getId() { return id; } // Retorna o identificador.
    public void setId(Long id) { this.id = id; } // Atualiza o identificador.
    public Caixa getCaixa() { return caixa; } // Retorna o caixa relacionado.
    public void setCaixa(Caixa caixa) { this.caixa = caixa; } // Atualiza o caixa relacionado.
    public String getTipo() { return tipo; } // Retorna o tipo da operação.
    public void setTipo(String tipo) { this.tipo = tipo; } // Atualiza o tipo da operação.
    public BigDecimal getValor() { return valor; } // Retorna o valor.
    public void setValor(BigDecimal valor) { this.valor = valor; } // Atualiza o valor.
    public String getObservacao() { return observacao; } // Retorna a observação.
    public void setObservacao(String observacao) { this.observacao = observacao; } // Atualiza a observação.
    public LocalDateTime getDataHora() { return dataHora; } // Retorna o horário.
    public void setDataHora(LocalDateTime dataHora) { this.dataHora = dataHora; } // Atualiza o horário.
    @Column(name = "operador_id")
    private Long operadorId;
    public Long getOperadorId() { return operadorId; }
    public void setOperadorId(Long id) { operadorId = id; }
}
