# Nexo PDV

Sistema de Ponto de Venda (PDV) desktop desenvolvido em **Java 25**, **Spring Boot 4.2**, **JavaFX** e **PostgreSQL 18**, focado em agilidade na frente de caixa, controle de turnos, integridade de estoque e segurança.

## Funcionalidades

- **Frente de Caixa Ágil:** Leitura por código de barras e multiplicação (`3*codigo`).
- **Operação por Teclado:** Atalhos dedicados (`F2` a `F12` e `Ctrl+L`).
- **Controle de Caixa:** Abertura, registro de vendas em Dinheiro/PIX/Cartão, fechamento com contagem física e geração de comprovante em TXT.
- **Gestão de Produtos (`F7`):** Cadastro, edição, ativação/inativação e baixa automática de estoque na venda.
- **Segurança & Perfis:** Autenticação com hash **BCrypt** e controle de acesso (`ADMIN` e `OPERADOR`).
- **Histórico & Reimpressão (`F12`):** Consulta de vendas realizadas e reemissão de cupom não fiscal.
- **Backup SQL:** Exportação de backup do banco de dados PostgreSQL.
- **Migrations Versionadas:** Banco gerenciado com **Flyway** (`V1` a `V6`) validado em base limpa.

## Tecnologias

- Java 25
- Spring Boot 4.2 (Data JPA / Hibernate 7)
- JavaFX 25
- PostgreSQL 18
- Flyway
- Spring Security (`BCryptPasswordEncoder`)
- Maven & JUnit 5

## Como Executar

1. Crie o banco `nexo_db` no PostgreSQL 18.
2. Defina a variável de ambiente `DB_PASSWORD` com a senha do seu usuário `postgres`:
   ```powershell
   $env:DB_PASSWORD="SUA_SENHA"
   
## Demonstração Visual

### Tela Principal do PDV
Frente de caixa ágil com leitura de código de barras, multiplicação (`3*codigo`), resumo do último item e atalhos de teclado.

![Tela Principal do PDV](Docs/Capturar_1.PNG)

### Tela de Venda em Andamento
![Tela do Sistema 2](Docs/Capturar_2.PNG)

### Comprovante de Venda / Fechamento
![Tela do Sistema 3](Docs/Capturar_3.PNG)

### Exemplo de Cupom Não Fiscal
- [Visualizar exemplo de cupom em PDF](Docs/Cupom_fiscal.pdf)
