package br.com.nexo.system.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column; // Mapeia colunas SQL.
import jakarta.persistence.Entity; // Marca a entidade JPA.
import jakarta.persistence.GeneratedValue; // Gera identificadores.
import jakarta.persistence.GenerationType; // Define a estratégia de ID.
import jakarta.persistence.Id; // Marca a chave primária.
import jakarta.persistence.Table; // Define a tabela associada.

@Entity // Registra o caixa no contexto JPA.
@Table(name = "caixa", schema = "public") // Mapeia a nova tabela operacional.
public class Caixa { // Representa um turno operacional.
    @Id // Marca a chave primária.
    @GeneratedValue(strategy = GenerationType.IDENTITY) // Usa BIGSERIAL do PostgreSQL.
    private Long id; // Guarda o identificador do turno.
    @Column(name = "data_abertura", nullable = false) // Mapeia a data de abertura.
    private LocalDateTime dataAbertura; // Guarda o início do turno.
    @Column(name = "data_fechamento") // Mapeia a data de fechamento.
    private LocalDateTime dataFechamento; // Guarda o encerramento do turno.
    @Column(name = "valor_inicial", nullable = false, precision = 12, scale = 2) // Mapeia o fundo inicial.
    private BigDecimal valorInicial; // Guarda o valor inicial do caixa.
    @Column(name = "valor_fechamento", precision = 12, scale = 2) // Mapeia o saldo de encerramento.
    private BigDecimal valorFechamento; // Guarda o saldo contado ao fechar.
    @Column(name = "status", nullable = false, length = 20) // Mapeia o estado do turno.
    private String status = "ABERTO"; // Inicia o caixa como aberto.
    @Column(name = "operador_abertura_id")
    private Long operadorAberturaId;
    @Column(name = "operador_fechamento_id")
    private Long operadorFechamentoId;
    @Column(name = "valor_contado", precision = 12, scale = 2)
    private BigDecimal valorContado;
    @Column(name = "diferenca_caixa", precision = 12, scale = 2)
    private BigDecimal diferencaCaixa;

    @Column(name = "chave_fechamento")
    private UUID chaveFechamento;
    @Column(name = "chave_abertura")
    private UUID chaveAbertura;
    @Column(name = "versao_fechamento", length = 64)
    private String versaoFechamento;

    public UUID getChaveFechamento() { return chaveFechamento; }
    public UUID getChaveAbertura() { return chaveAbertura; }
    public void setChaveAbertura(UUID chave) { chaveAbertura = chave; }
    public String getVersaoFechamento() { return versaoFechamento; }
    public void registrarFechamentoWeb(UUID chave, String versao) {
        chaveFechamento = chave;
        versaoFechamento = versao;
    }

    public Caixa() { } // Fornece construtor exigido pelo JPA.
    public Long getId() { return id; } // Retorna o identificador.
    public void setId(Long id) { this.id = id; } // Atualiza o identificador.
    public LocalDateTime getDataAbertura() { return dataAbertura; } // Retorna a abertura.
    public void setDataAbertura(LocalDateTime dataAbertura) { this.dataAbertura = dataAbertura; } // Atualiza a abertura.
    public LocalDateTime getDataFechamento() { return dataFechamento; } // Retorna o fechamento.
    public void setDataFechamento(LocalDateTime dataFechamento) { this.dataFechamento = dataFechamento; } // Atualiza o fechamento.
    public BigDecimal getValorInicial() { return valorInicial; } // Retorna o fundo inicial.
    public void setValorInicial(BigDecimal valorInicial) { this.valorInicial = valorInicial; } // Atualiza o fundo inicial.
    public BigDecimal getValorFechamento() { return valorFechamento; } // Retorna o saldo contado.
    public void setValorFechamento(BigDecimal valorFechamento) { this.valorFechamento = valorFechamento; } // Atualiza o saldo contado.
    public String getStatus() { return status; } // Retorna o status atual.
    public void setStatus(String status) { this.status = status; } // Atualiza o status atual.
    public Long getOperadorAberturaId() { return operadorAberturaId; }
    public void setOperadorAberturaId(Long id) { operadorAberturaId = id; }
    public Long getOperadorFechamentoId() { return operadorFechamentoId; }
    public void setOperadorFechamentoId(Long id) { operadorFechamentoId = id; }
    public BigDecimal getValorContado() { return valorContado; }
    public BigDecimal getDiferencaCaixa() { return diferencaCaixa; }
    public void registrarContagem(BigDecimal contado, BigDecimal previsto) {
        valorContado = contado;
        diferencaCaixa = contado.subtract(previsto);
    }
}
