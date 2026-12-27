package br.com.nexo.system.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.security.crypto.password.PasswordEncoder;

@Entity
@Table(name = "usuarios", schema = "public")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nome", nullable = false, length = 120)
    private String nome;

    @Column(name = "login", nullable = false, unique = true, length = 50)
    private String login;

    @Column(name = "senha", nullable = false, length = 255)
    private String senha;

    @Column(name = "perfil", nullable = false, length = 20)
    private String perfil;

    @Column(name = "ativo", nullable = false)
    private Boolean ativo = true;

    @Column(name = "redefinicao_pendente", nullable = false)
    private boolean redefinicaoPendente;

    @Column(name = "cargo_funcao", length = 120)
    private String cargoFuncao;
    @Column(name = "contato", length = 160)
    private String contato;
    @Column(name = "observacao_solicitacao", length = 500)
    private String observacaoSolicitacao;
    @Column(name = "solicitacao_pendente", nullable = false)
    private boolean solicitacaoPendente;

    public boolean isRedefinicaoPendente() { return redefinicaoPendente; }
    public void exigirRedefinicao() {
        senha = "{RESET_REQUIRED}";
        ativo = false;
        redefinicaoPendente = true;
    }
    public void concluirRedefinicao(String novaSenha, PasswordEncoder encoder) {
        definirSenha(novaSenha, encoder);
        redefinicaoPendente = false;
        ativo = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getLogin() { return login; }
    public void setLogin(String login) { this.login = login; }
    public String getSenha() { return senha; }
    /** Define uma senha armazenando apenas sua representação BCrypt. */
    public void definirSenha(String senha, PasswordEncoder passwordEncoder) {
        if (senha == null || senha.isBlank()) {
            throw new IllegalArgumentException("A senha não pode ser vazia.");
        }
        this.senha = passwordEncoder.encode(senha);
    }
    public String getPerfil() { return perfil; }
    public void setPerfil(String perfil) { this.perfil = perfil; }
    public Boolean getAtivo() { return ativo; }
    public void setAtivo(Boolean ativo) { this.ativo = ativo; }
    public String getCargoFuncao() { return cargoFuncao; }
    public void setCargoFuncao(String cargoFuncao) { this.cargoFuncao = cargoFuncao; }
    public String getContato() { return contato; }
    public void setContato(String contato) { this.contato = contato; }
    public String getObservacaoSolicitacao() { return observacaoSolicitacao; }
    public void setObservacaoSolicitacao(String observacaoSolicitacao) { this.observacaoSolicitacao = observacaoSolicitacao; }
    public boolean isSolicitacaoPendente() { return solicitacaoPendente; }
    public void setSolicitacaoPendente(boolean solicitacaoPendente) { this.solicitacaoPendente = solicitacaoPendente; }
}
