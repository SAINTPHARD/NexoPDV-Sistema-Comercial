# Nexo PDV — Sistema Comercial

Aplicação desktop de ponto de venda (PDV), desenvolvida em Java e JavaFX, com persistência PostgreSQL e regras de negócio em Spring Boot. O projeto foi desenvolvido para demonstrar a operação de um caixa comercial, a integridade transacional das vendas e a organização das camadas de software.

> Projeto de portfólio e demonstração técnica. Emite comprovantes **não fiscais** e registra as formas de pagamento manualmente; não emite NFC-e/NF-e nem realiza integração TEF ou confirmação automática de PIX.

## Funcionalidades

- Frente de caixa por código de barras, inclusive multiplicação (`3*codigo`), cálculo de subtotal e cancelamento de itens antes da conclusão.
- Registro de vendas em dinheiro, PIX, cartão de débito e crédito; cálculo de troco em dinheiro.
- Gestão de produtos, preço, estoque, ativação/inativação e reposição.
- Abertura de turno, sangria, suprimento e fechamento com conferência do dinheiro físico, saldo previsto e divergência.
- Autenticação local com BCrypt, perfis ADMIN/OPERADOR e autorização de supervisor para operações administrativas.
- Rastreabilidade de novos registros: operador da venda, abertura, fechamento e movimentações; informações dos produtos preservadas no comprovante.
- Histórico das últimas 50 vendas, reimpressão e exportação de comprovantes não fiscais em TXT.
- Dashboard gerencial por período, faturamento por pagamento, ticket médio e ranking de produtos por faturamento.
- Backup SQL por `pg_dump`, com retenção dos 15 backups mais recentes gerados pelo sistema.

## Tecnologias

| Componente | Tecnologia |
|---|---|
| Linguagem | Java 25 |
| Interface desktop | JavaFX 25, FXML e CSS |
| Camada de negócio | Spring Boot 4.2.0 |
| Persistência | Spring Data JPA / Hibernate |
| Banco de dados | PostgreSQL 18 |
| Migrations | Flyway (V1–V8) |
| Segurança | BCrypt / Spring Security Crypto |
| Build e testes | Maven Wrapper, JUnit 5 e GitHub Actions |

## Arquitetura

```mermaid
flowchart TD
    UI["JavaFX — FXML e controladores"]
    D["DTO — linhas de venda"]
    S["Serviços — venda, caixa, produtos, autenticação e relatórios"]
    R["Repositórios Spring Data JPA"]
    DB[("PostgreSQL 18")]
    F["Flyway V1–V8"]
    UI --> D --> S --> R --> DB
    UI --> S
    F --> DB
```

- `domain/`: entidades e tipos do domínio.
- `dto/`: dados transportados entre interface e serviços.
- `service/`: regras de negócio, transações, autenticação, relatórios e backups.
- `repository/`: consultas e persistência.
- `ui/`: controladores JavaFX e diálogos separados.
- `src/main/resources/db/migration/`: histórico versionado do schema.

A aplicação executa localmente, sem um servidor HTTP exposto. O estoque é atualizado na mesma transação da venda e o fechamento consulta os valores do turno no banco. A revisão utiliza bloqueios de registros, versionamento otimista dos produtos e validações no serviço.

## Pré-requisitos

- JDK 25 instalado (`java -version` e `JAVA_HOME`).
- PostgreSQL 18 em execução, com permissão para criar/usar bancos de dados locais.
- Conexão de rede para a primeira resolução das dependências do Maven Wrapper.
- `pg_dump` compatível com a versão do servidor para gerar backups.
- Windows com `jpackage` do JDK 25 para o empacotamento distribuível.

## Como executar

Clone o repositório e entre na raiz:

```bash
git clone https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial.git
cd NexoPDV-Sistema-Comercial
```

Crie um banco vazio chamado `nexo_db` no PostgreSQL. O Flyway prepara o schema automaticamente ao iniciar a aplicação.

### Windows (PowerShell 5.1 ou superior)

```powershell
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Senha do banco" -AsSecureString)).Password

# Somente na primeira configuração ou após a migração de contas legadas.
$env:NEXO_ADMIN_INITIAL_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Nova senha exclusiva do administrador" -AsSecureString)).Password
$env:NEXO_OPERATOR_INITIAL_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Nova senha exclusiva do operador" -AsSecureString)).Password

.\mvnw.cmd javafx:run
```

### Linux/macOS (terminal Bash)

```bash
export DB_USERNAME=postgres
read -rs -p "Senha do banco: " DB_PASSWORD; echo
export DB_PASSWORD
read -rs -p "Nova senha do administrador: " NEXO_ADMIN_INITIAL_PASSWORD; echo
export NEXO_ADMIN_INITIAL_PASSWORD
read -rs -p "Nova senha do operador: " NEXO_OPERATOR_INITIAL_PASSWORD; echo
export NEXO_OPERATOR_INITIAL_PASSWORD

bash ./mvnw javafx:run
```

A conexão padrão usa `jdbc:postgresql://localhost:5432/nexo_db`. Para outra configuração, defina `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` no ambiente. Para produção, utilize um usuário PostgreSQL com privilégios mínimos, em vez do superusuário.

### Configuração segura das contas locais

As contas de demonstração `admin` e `caixa` são configuradas com **senhas diferentes**, de pelo menos 12 caracteres e no máximo 72 bytes em UTF-8. As variáveis de senha inicial são usadas somente para redefinir contas pendentes; usuários com credenciais válidas não são sobrescritos. Não versione senhas, dumps ou dados de clientes.

Ao atualizar uma base existente, faça um backup antes de iniciar. A V7 invalida credenciais legadas em texto simples; a inicialização também detecta senhas de demonstração já convertidas para BCrypt nas duas contas iniciais. Usuários legados adicionais ficam bloqueados até uma redefinição administrativa segura. Se uma conta inicial estiver pendente, configure a variável correspondente e reinicie. Ao concluir a configuração, remova as variáveis de senha inicial do ambiente. Não use as senhas históricas de demonstração.

## Atalhos

| Tecla | Operação |
|---|---|
| F2 | Buscar produto |
| F4 | Cancelar último item |
| F5 | Finalizar venda |
| F6 | Informar CPF/CNPJ do consumidor (opcional) |
| F7 | Gestão de produtos |
| F8 | Cancelar venda em andamento |
| F10 | Menu do caixa, movimentos, fechamento e backup |
| F11 | Relatórios gerenciais |
| F12 | Histórico e reimpressão |
| Ctrl+L | Trocar operador |

Algumas funções exigem ADMIN ou autorização de supervisor. Finalize ou cancele uma venda antes de trocar o operador.

## Testes e validação

Os testes de integração utilizam **bancos descartáveis dedicados**, distintos de `nexo_db`. Crie `nexo_db_test` e `nexo_db_teste` em um PostgreSQL local para executar o conjunto padrão. Os testes de venda limpam tabelas do primeiro banco; nunca use dados reais.

```powershell
$env:DB_USERNAME_TEST="postgres"
$env:DB_PASSWORD_TEST=[System.Net.NetworkCredential]::new('', (Read-Host "Senha do banco de teste" -AsSecureString)).Password
.\mvnw.cmd -B clean verify
```

No Linux/macOS, use `bash ./mvnw -B clean verify` após definir as variáveis de teste. O teste de upgrade V6→V8 exige um terceiro banco **vazio e descartável**, `nexo_db_upgrade_test`, e a variável `NEXO_RUN_UPGRADE_TEST=true`. O restante da suíte é executado normalmente sem essa variável. A CI cria os três bancos e habilita o teste de upgrade.

Para validar as migrations do zero no Windows:

```powershell
.\validar-migrations.ps1
```

**Atenção:** esse script recria exclusivamente `nexo_db_teste`; confirme que se trata de um banco de teste descartável antes de executá-lo.

## Gerar o executável (Windows)

Depois de executar os testes com sucesso, utilize:

```powershell
.\gerar-executavel.bat
```

O script empacota o JAR e gera uma imagem de aplicação em `dist/NexoPDV/NexoPDV.exe` utilizando o JDK 25. A pasta `dist`, os backups, os cupons TXT e os relatórios não são versionados. O empacotamento não substitui a validação anterior dos testes.

## Demonstração visual

Capturas da versão demonstrativa anterior à revisão final; a conferência física de caixa foi acrescentada posteriormente.

### Tela Principal do PDV
Frente de caixa ágil com leitura de código de barras, multiplicação (`3*codigo`), resumo do último item e atalhos de teclado.

![Tela Principal do PDV](Docs/Capturar_1.PNG)

### Tela de Venda em Andamento
Registro de itens no cupom com cálculo automático do subtotal e identificação do produto.

![Tela de Venda em Andamento](Docs/Capturar_2.PNG)

### Comprovante de Venda
Pré-visualização do cupom não fiscal logo após a conclusão da venda.

![Comprovante de Venda](Docs/Capturar_3.PNG)

### Comprovante de Venda (Segundo Exemplo)
Outra venda concluída, com dois itens registrados, pagamento em dinheiro e cálculo de troco.

![Segundo exemplo de comprovante não fiscal](Docs/comprovante-venda-2.webp)

### Fechamento de Caixa (`F10`)
Estado de caixa fechado e resumo do turno com fundo inicial, vendas em dinheiro, suprimentos, sangrias e saldo previsto. A revisão final também registra o valor efetivamente contado e a diferença de caixa.

![Fechamento da Caixa](Docs/fechamento-caixa.webp)

![Resumo do Fechamento de Caixa](Docs/resumo-fechamento-caixa.png)

### Exemplo de Cupom Não Fiscal
![Exemplo de Cupom Não Fiscal](Docs/exemplo-cupom.png)

- [Visualizar exemplo de cupom em PDF](Docs/Cupom_fiscal.pdf)

## Limitações e evolução

- O projeto não emite documento fiscal, não processa pagamentos online e não possui integração comprovada com balanças ou ESC/POS; a impressão usa o recurso disponível no sistema operacional.
- O documento do consumidor é opcional e possui validação de formato básico; não há integração com serviços de validação cadastral.
- As capturas demonstram dados fictícios. O histórico legado pode não possuir identificação de operador ou snapshots de produtos, e esses dados não são inventados durante a migration.
- Antes de uso operacional, valide instalação, impressão, concorrência, restauração dos backups, proteção de dados e fluxos de autenticação em ambiente controlado.

## Autor

Robedson Saint Phard — Bacharel em Ciência da Computação.

[Perfil no GitHub](https://github.com/SAINTPHARD)

## Licença

Licença de distribuição ainda não definida pelo autor.
