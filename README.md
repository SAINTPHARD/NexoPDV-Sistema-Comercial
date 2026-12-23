# Nexo PDV

![Java 25](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![JavaFX 25](https://img.shields.io/badge/JavaFX-25-007396?style=for-the-badge&logo=java&logoColor=white)
![PostgreSQL 18](https://img.shields.io/badge/PostgreSQL-18-316192?style=for-the-badge&logo=postgresql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-Migrations-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-Build-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
[![Licença MIT](https://img.shields.io/badge/Licen%C3%A7a-MIT-yellow?style=for-the-badge)](LICENSE)

Sistema de Ponto de Venda (PDV) desktop desenvolvido em **Java 25**, **Spring Boot 4.2**, **JavaFX 25** e **PostgreSQL 18**, focado em agilidade na frente de caixa, controle de turnos, integridade de estoque e segurança.

> Projeto de portfólio e demonstração técnica. Emite comprovantes **não fiscais** e registra pagamentos manualmente; não emite NFC-e/NF-e, não integra TEF e não confirma transações PIX automaticamente.


## Download do aplicativo — v1.0.0

**Windows 64 bits — instalador com ambiente de execução Java incluído.** Não é necessário instalar o JDK nem o Maven para utilizar o aplicativo. O PostgreSQL 18 é instalado separadamente.

| Arquivo | Download |
|---|---|
| Instalador Windows (101,83 MiB) | **[Baixar NexoPDV-1.0.0.exe](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/releases/download/v1.0.0/NexoPDV-1.0.0.exe)** |
| Verificação de integridade (SHA-256) | [Baixar NexoPDV-1.0.0.exe.sha256](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/releases/download/v1.0.0/NexoPDV-1.0.0.exe.sha256) |
| Notas da versão e código-fonte | [Release v1.0.0](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/releases/tag/v1.0.0) |
| Novas versões | [Todas as releases](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/releases) |

### Instalação rápida

1. Instale e configure o PostgreSQL 18 e crie um banco dedicado. Para o recurso de backup, tenha o cliente `pg_dump` compatível.
2. Baixe o instalador e o arquivo SHA-256. No PowerShell, na pasta de download, compare o resultado do comando `Get-FileHash .\NexoPDV-1.0.0.exe -Algorithm SHA256` com o checksum fornecido.
3. Se houver uma versão preliminar 1.0.0 instalada, desinstale-a pelo Windows, preservando os bancos, os backups e a pasta `%LOCALAPPDATA%\NexoPDVData`.
4. Instale o Nexo PDV, abra o aplicativo pelo atalho e configure a conexão pelo assistente gráfico. Se as contas iniciais estiverem pendentes, defina senhas distintas para `admin` e `caixa`.

### Status e evidências da v1.0.0

- **Código-fonte da release:** [tag v1.0.0](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/tree/v1.0.0), commit `47ed571`.
- **Testes locais:** conforme as notas da release, `mvnw.cmd clean verify` concluiu 22 testes, sem falhas, erros ou testes ignorados, no Windows com Java 25 e PostgreSQL 18.3.
- **Versão instalada:** em 21/12/2026, o autor confirmou a abertura pelo atalho, uma venda em dinheiro com troco, a baixa de estoque, a geração de backup e o fechamento do caixa. O backup foi restaurado em banco isolado, e as consultas confirmaram a venda e o estoque.
- **CI remoto:** o workflow está configurado, mas a validação bem-sucedida no GitHub Actions ainda não foi confirmada. As execuções recentes apresentam estado de falha, sem etapas registradas; isso não comprova falha dos testes locais. Consulte o [histórico do CI](https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial/actions/workflows/ci.yml).
- **Distribuição:** o instalador não é assinado digitalmente. Verifique o SHA-256 e valide os fluxos em ambiente de teste antes de utilizar o sistema em operações reais.

Os binários são disponibilizados como assets da release, e não no histórico do código-fonte. Para desenvolver ou compilar, consulte as instruções abaixo.

## Funcionalidades

Esta seção descreve o desktop; para o módulo React/API desta branch, consulte [Desenvolvimento da versão web](#desenvolvimento-da-versão-web).

- **Frente de caixa:** digitação ou leitura de código de barras, entrada de quantidade no formato `3*codigo`, subtotal por item, subtotal da venda e cancelamento do último item ou da venda em andamento.
- **Operação por teclado:** atalhos dedicados para as principais funções do PDV.
- **Controle de caixa:** abertura de turno, registro manual de pagamentos em dinheiro, PIX, cartão de débito e crédito, cálculo de troco em dinheiro, sangria, suprimento e fechamento com conferência do dinheiro físico e registro de divergências.
- **Gestão de produtos (`F7`):** cadastro, edição, ativação/inativação, reposição e baixa automática de estoque na mesma transação da venda.
- **Segurança e perfis:** autenticação com hash BCrypt, perfis `ADMIN` e `OPERADOR` e autorização de supervisor para operações administrativas.
- **Histórico e reimpressão (`F12`):** consulta das últimas 50 vendas, reemissão de comprovante não fiscal e exportação em TXT.
- **Relatórios gerenciais (`F11`):** faturamento por período e forma de pagamento, quantidade de vendas concluídas, ticket médio, ranking dos 10 produtos por faturamento e exportação em TXT.
- **Rastreabilidade:** identificação do operador nos novos registros e preservação dos dados dos produtos nos comprovantes.
- **Backup SQL:** exportação por `pg_dump`, com confirmação do caminho e retenção dos 15 backups gerenciados mais recentes por pasta de destino. A restauração é realizada externamente com ferramentas do PostgreSQL.
- **Migrations versionadas:** banco gerenciado com Flyway (`V1` a `V10` nesta branch), com testes de base limpa e atualização `V6` → `V10`. A release publicada utiliza o schema anterior.

## Tecnologias

- Java 25
- Spring Boot 4.2.0 (Spring Data JPA / Hibernate)
- JavaFX 25 (FXML e CSS)
- PostgreSQL 18
- Flyway
- Spring Security (hash BCrypt e autenticação HTTP por sessão no modo web)
- React e Vite (terminal web nesta branch)
- JNA / Windows DPAPI (proteção opcional da senha do PostgreSQL)
- Maven Wrapper, JUnit e GitHub Actions

## Estrutura do Projeto

Esta é a estrutura principal do repositório e das pastas geradas durante a execução ou o empacotamento:

```text
NexoPDV-Sistema-Comercial/
├── .github/workflows/          # Integração contínua com GitHub Actions
├── assets/                     # Ícone ICO do executável Windows
├── Docs/                       # Capturas de tela, guia web e comprovantes
├── frontend/                   # Terminal React e testes JavaScript
├── cupons/                     # Comprovantes TXT (gerada durante a execução)
├── backups/                    # Backups SQL (gerada durante a execução)
├── dist/                       # Imagem da aplicação (gerada após o build)
│   └── NexoPDV/
│       └── NexoPDV.exe         # Aplicativo desktop Windows
├── src/
│   ├── main/
│   │   ├── java/               # Código-fonte Java
│   │   └── resources/          # FXML, CSS, ícone PNG e migrations Flyway (V1–V10)
│   └── test/                   # Testes unitários e de integração
├── target/                     # Artefatos compilados pelo Maven (gerada)
├── mvnw / mvnw.cmd              # Maven Wrapper
├── gerar-executavel.bat         # Script para empacotar a aplicação Windows
├── validar-migrations.ps1       # Script para verificar migrations em base descartável
├── pom.xml                     # Dependências e configuração do projeto
└── README.md                   # Documentação
```

As pastas `cupons/`, `backups/`, `dist/`, `target/` e `relatorios/` são geradas localmente e não são versionadas. No modo de configuração gráfica, os backups ficam no diretório de dados do usuário descrito abaixo.

### Arquitetura

```mermaid
flowchart TD
    UI["JavaFX — FXML e controladores"]
    D["DTO — linhas de venda"]
    S["Serviços — venda, caixa, produtos, autenticação e relatórios"]
    R["Repositórios Spring Data JPA"]
    DB[("PostgreSQL 18")]
    F["Flyway V1–V10"]
    UI --> D --> S --> R --> DB
    UI --> S
    F --> DB
```

- `config/`: configuração local de conexão, proteção DPAPI e codificador BCrypt.
- `domain/`: entidades e tipos do domínio.
- `dto/`: dados transportados entre interface e serviços.
- `service/`: regras de negócio, transações, autenticação, relatórios e backups.
- `repository/`: consultas e persistência.
- `ui/`: controladores JavaFX e diálogos.
- `src/main/resources/db/migration/`: histórico versionado do schema.

Por padrão, a aplicação executa como desktop JavaFX, sem servidor HTTP exposto (`spring.main.web-application-type=none`). A interface chama os serviços Java diretamente. Nesta branch, o modo opcional `--web` expõe a API REST local e usa os mesmos serviços; o instalador v1.0.0 não contém esse modo. As vendas e as atualizações de estoque usam transações, bloqueios de registros e versionamento otimista dos produtos. A operação com PostgreSQL local não depende de conexão à internet; o banco de dados precisa estar acessível.

## Como Baixar e Executar

### Pré-requisitos para desenvolvimento e compilação

- **JDK 25** instalado; inclua o `jpackage` para empacotar a aplicação no Windows.
- **Maven Wrapper** (`mvnw` / `mvnw.cmd`) e conexão de rede para a primeira resolução das dependências; não é necessário instalar o Maven globalmente.
- **PostgreSQL 18** em execução, com permissão para criar/usar bancos de dados locais.
- **`pg_dump`** compatível com o servidor PostgreSQL para gerar backups.

Confirme que o Java e o Maven usam o mesmo JDK 25:

```powershell
java -version
.\mvnw.cmd -v
```

Se o Maven mostrar outra versão do Java, ajuste `JAVA_HOME` e o `PATH` antes de continuar.

### 1. Baixar o Projeto

**Opção A — Via Git**

```bash
git clone https://github.com/SAINTPHARD/NexoPDV-Sistema-Comercial.git
cd NexoPDV-Sistema-Comercial
```

**Opção B — Via download ZIP**

1. Na página do repositório GitHub, clique no botão verde **Code**.
2. Selecione **Download ZIP**.
3. Extraia o conteúdo em uma pasta e abra o terminal na raiz do projeto extraído.

### Configuração gráfica (executável Windows)

Ao iniciar o executável pelo atalho pela primeira vez, o assistente permite informar servidor,
porta, banco já criado, usuário PostgreSQL e senha. Use **Testar conexão** (não altera tabelas)
e depois **Salvar e conectar** para iniciar o Spring Boot e aplicar as migrations Flyway.
Caso as contas iniciais estejam pendentes, a interface solicitará senhas distintas para
`admin` e `caixa` (12 caracteres no mínimo, 72 bytes UTF-8 no máximo). As contas ativas
não são redefinidas.

- A configuração fica em `%LOCALAPPDATA%\NexoPDVData\configuracao.properties`, fora da pasta de instalação.
- A opção **Lembrar senha neste usuário do Windows** usa DPAPI (escopo do usuário, não da máquina).
  Sem marcar a opção, somente os dados não secretos são salvos e o aplicativo pede novamente
  a senha PostgreSQL na próxima execução. Em Linux/macOS, a senha não é guardada.
- As senhas do PDV não são salvas nesse arquivo; permanecem como hashes BCrypt no banco.
- Se a senha do banco mudar, o aplicativo volta ao assistente. Na tela de login,
  **Configurar conexão** permite trocar os dados do terminal.
- Para servidores remotos, o assistente exige TLS com verificação do nome do servidor.
  Configure a CA confiável para JDBC e para `pg_dump`; use um usuário PostgreSQL com privilégios
  adequados, não o superusuário, em produção.
- Os backups pelo assistente são salvos em `%LOCALAPPDATA%\NexoPDVData\backups\<banco>-<identificador>`,
  isolados por endereço/banco. A confirmação exibe nome e caminho copiável e oferece **Abrir pasta**.
  Backups gravados em destinos anteriores não são migrados pelo assistente. No destino atual, a retenção mantém os 15 arquivos gerenciados mais recentes; mantenha cópias externas e teste periodicamente sua restauração.
- A instalação não inclui o servidor PostgreSQL. Crie o banco antes de iniciar o assistente.
  As variáveis de ambiente e argumentos explícitos descritos abaixo continuam disponíveis
  para desenvolvimento/automação; eles dispensam o assistente. Para usar a interface apesar
  de variáveis anteriores, execute o aplicativo com `--configurar-banco`.

### 2. Configurar o Banco de Dados (modo terminal/desenvolvimento)

1. Abra o **pgAdmin** ou o terminal `psql` do PostgreSQL 18 e crie um banco vazio, somente se ele ainda não existir:

```sql
CREATE DATABASE nexo_db;
```

2. No **PowerShell 5.1 ou superior**, configure a conexão. Use a senha real do PostgreSQL quando o terminal solicitar, sem registrá-la em código ou no README:

```powershell
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Senha do banco" -AsSecureString)).Password
```

O endereço padrão é `jdbc:postgresql://localhost:5432/nexo_db`. Para outra configuração, defina `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` no ambiente. Utilize uma conta PostgreSQL com privilégios adequados; evite o superusuário em produção.

As tabelas e os dados iniciais serão preparados automaticamente pelo Flyway na primeira execução.

### 3. Configurar as credenciais iniciais do PDV

Na primeira execução ou após a migração de credenciais legadas, defina duas senhas fortes e **diferentes** (mínimo de 12 caracteres, máximo de 72 bytes em UTF-8):

```powershell
$env:NEXO_ADMIN_INITIAL_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Nova senha exclusiva do administrador" -AsSecureString)).Password
$env:NEXO_OPERATOR_INITIAL_PASSWORD=[System.Net.NetworkCredential]::new('', (Read-Host "Nova senha exclusiva do operador" -AsSecureString)).Password
```

As contas iniciais são `admin` (perfil ADMIN) e `caixa` (perfil OPERADOR). As variáveis são usadas somente para contas pendentes; credenciais válidas não são sobrescritas. Depois da configuração, encerre o processo e remova as variáveis de senha inicial do ambiente com `Remove-Item Env:NEXO_ADMIN_INITIAL_PASSWORD, Env:NEXO_OPERATOR_INITIAL_PASSWORD -ErrorAction SilentlyContinue` no PowerShell.

> Ao atualizar um banco existente, faça um backup antes de iniciar. A V7 bloqueia senhas legadas em texto simples e o provisionamento também detecta as senhas de demonstração das contas iniciais já convertidas para BCrypt. Contas legadas adicionais exigem redefinição administrativa segura. Não versione senhas, dumps ou dados de clientes.

### 4. Executar o Sistema

Com o banco e as variáveis de ambiente configurados no mesmo terminal:

**Via Maven (desenvolvimento no Windows)**

```powershell
.\mvnw.cmd javafx:run
```

O plugin Spring Boot também está configurado para a classe `Launcher`; alternativamente, utilize `.\mvnw.cmd spring-boot:run`.

**Via executável desktop (Windows, após gerar o build)**

```powershell
.\dist\NexoPDV\NexoPDV.exe
```

**Via Maven (Linux/macOS, terminal Bash)**

```bash
export DB_USERNAME=postgres
read -rs -p "Senha do banco: " DB_PASSWORD; echo
export DB_PASSWORD
# Somente na primeira configuração ou se as contas estiverem pendentes:
read -rs -p "Nova senha do administrador: " NEXO_ADMIN_INITIAL_PASSWORD; echo
export NEXO_ADMIN_INITIAL_PASSWORD
read -rs -p "Nova senha do operador: " NEXO_OPERATOR_INITIAL_PASSWORD; echo
export NEXO_OPERATOR_INITIAL_PASSWORD
bash ./mvnw javafx:run
```

## Atalhos do PDV

| Tecla | Operação |
|---|---|
| `F2` | Buscar produto |
| `F4` | Cancelar último item |
| `F5` | Finalizar venda |
| `F6` | Informar CPF/CNPJ do consumidor (opcional) |
| `F7` | Gestão de produtos |
| `F8` | Cancelar venda em andamento |
| `F10` | Menu do caixa, movimentações, fechamento e backup |
| `F11` | Relatórios gerenciais |
| `F12` | Histórico e reimpressão |
| `Ctrl+L` | Trocar operador |

Algumas operações exigem o perfil ADMIN ou a autorização de supervisor. Finalize ou cancele uma venda antes de trocar o operador.

## Testes e Validação

Os testes de integração usam bancos descartáveis, separados do banco operacional `nexo_db`:

| Banco | Finalidade |
|---|---|
| `nexo_db_test` | Integração de vendas e autenticação |
| `nexo_db_teste` | Validação das migrations em base limpa |
| `nexo_db_upgrade_test` | Atualização de V6 para V10 nesta branch; deve estar vazio |

**Nunca utilize dados reais nesses bancos:** os testes de venda limpam tabelas. Antes da primeira execução, crie os três bancos descartáveis no PostgreSQL local (porta padrão 5432), com as permissões necessárias para aplicar migrations e gravar dados. O banco `nexo_db_teste` deve estar limpo para validar a criação do schema; `nexo_db_upgrade_test` deve estar vazio antes de cada execução do teste de upgrade.

```powershell
$env:DB_USERNAME_TEST="postgres"
$env:DB_PASSWORD_TEST=[System.Net.NetworkCredential]::new('', (Read-Host "Senha do banco de teste" -AsSecureString)).Password
$env:NEXO_RUN_UPGRADE_TEST="true"
.\mvnw.cmd -B -ntp clean verify
```

Sem `NEXO_RUN_UPGRADE_TEST=true`, o teste de upgrade é ignorado. No Linux/macOS, use `bash ./mvnw -B -ntp clean verify` após configurar as variáveis de teste. O workflow do GitHub Actions está configurado para preparar os três bancos descartáveis no Linux e executar a suíte, além de testar a configuração local em Windows. O sucesso da execução remota ainda não foi confirmado.

Para verificar as migrations do zero no Windows, use `.\validar-migrations.ps1` somente depois de confirmar que `nexo_db_teste` é descartável: o script recria esse banco.

## Compilação e Empacotamento (Gerar o `.exe`)

### 1. Gerar o `.jar` executável

Depois de concluir a suíte de testes com sucesso, na raiz do projeto execute:

```powershell
.\mvnw.cmd -B -ntp clean package -DskipTests
```

O JAR do Spring Boot será gerado em `target/system-0.0.1-SNAPSHOT.jar`. A opção `-DskipTests` evita repetir os testes durante o empacotamento; não substitui a validação anterior.

### 2. Gerar o executável desktop com `jpackage`

O repositório inclui o script de empacotamento para Windows, que valida o JDK 25, prepara apenas o JAR de distribuição e usa o `jpackage` para gerar a imagem da aplicação:

```powershell
.\gerar-executavel.bat
```

O script substitui a imagem anterior em `dist/NexoPDV`. Se você precisar preservá-la, copie essa pasta antes de executar.

Ao final, a aplicação estará disponível em **`dist/NexoPDV/NexoPDV.exe`**. Mantenha a pasta completa `NexoPDV/` ao distribuir a imagem, pois ela inclui os arquivos e a runtime necessários.

Para quem prefere executar o `jpackage` manualmente, o roteiro equivalente é:

```powershell
New-Item -ItemType Directory -Force ".\target\dist-input" | Out-Null
Copy-Item ".\target\system-0.0.1-SNAPSHOT.jar" ".\target\dist-input\" -Force

# Escolha um destino sem imagem anterior ou mova a pasta antiga antes de continuar.
& "$env:JAVA_HOME\bin\jpackage.exe" `
  --type app-image `
  --name "NexoPDV" `
  --app-version "1.0.0" `
  --vendor "Nexo System" `
  --icon ".\assets\NexoPDV.ico" `
  --input ".\target\dist-input" `
  --main-jar "system-0.0.1-SNAPSHOT.jar" `
  --main-class org.springframework.boot.loader.launch.JarLauncher `
  --java-options "--enable-native-access=ALL-UNNAMED" `
  --java-options "-Dprism.lcdtext=true" `
  --java-options "-Dprism.subpixeltext=true" `
  --dest ".\dist"
```

O executável incorpora `assets/NexoPDV.ico` usando `jpackage --icon`. O ícone da janela de login e da tela principal é carregado de `src/main/resources/icons/NexoPDV.png` pela JavaFX. Ambos representam a mesma identidade visual.

## Demonstração Visual

As capturas abaixo mostram o Nexo PDV desktop em uma versão demonstrativa anterior à revisão final da v1.0.0. Os valores e os turnos citados nas legendas correspondem aos exemplos exibidos nas imagens. A conferência do dinheiro físico e o registro de divergências foram acrescentados posteriormente e não aparecem nestes prints.

### 1. Tela principal do PDV — caixa livre

Estado inicial da frente de caixa: indicador **CAIXA LIVRE**, mensagem **Aguardando produto...**, campo de código de barras vazio, cupom sem itens, quantidade zero e subtotal de **R$ 0,00**. Os atalhos estão na parte inferior. Nenhum produto foi registrado nesta captura.

![Tela principal do PDV com caixa livre e subtotal zerado](Docs/Capturar_1.PNG)

### 2. Venda em andamento

Tela com indicador **VENDA EM ANDAMENTO** e quatro itens no cupom (leite, arroz, café e açúcar). O último item registrado é açúcar refinado de 1 kg (R$ 4,79); o subtotal da venda é **R$ 53,68**.

![Venda em andamento com quatro produtos e subtotal de R$ 53,68](Docs/Capturar_2.PNG)

### 3. Venda concluída — comprovante não fiscal

Pré-visualização do comprovante da venda nº 16, após a finalização da compra de quatro produtos. O total foi de **R$ 53,68**, com pagamento em dinheiro de **R$ 100,00** e troco de **R$ 46,32**. A tela permite salvar o documento em TXT ou imprimir.

![Comprovante não fiscal da venda nº 16 com total de R$ 53,68 e troco de R$ 46,32](Docs/Capturar_3.PNG)

### 4. Exemplo do comprovante não fiscal

Visualização do documento da mesma compra de quatro produtos, sem a interface do PDV. O comprovante é explicitamente identificado como **sem validade fiscal**.

![Documento não fiscal de quatro produtos, total de R$ 53,68 e troco de R$ 46,32](Docs/exemplo-cupom.png)

- [Visualizar exemplo de comprovante não fiscal em PDF](Docs/Cupom_fiscal.pdf)

### 5. Segundo exemplo de venda concluída

Comprovante não fiscal da venda nº 18, com dois cafés de R$ 18,50 cada, total de **R$ 37,00**, pagamento em dinheiro de **R$ 50,00** e troco de **R$ 13,00**.

![Comprovante não fiscal da venda nº 18 com dois cafés e troco de R$ 13,00](Docs/comprovante-venda-2.webp)

### 6. Fechamento de caixa — turno nº 002 (`F10`)

Tela do PDV com status **CAIXA FECHADO** e pré-visualização do fechamento: fundo inicial de R$ 500,00, uma venda concluída de R$ 37,00, sem suprimentos ou sangrias e saldo final de **R$ 537,00**. O documento pode ser salvo em TXT ou impresso.

![Caixa fechado e resumo do turno nº 002 com saldo final de R$ 537,00](Docs/fechamento-caixa.webp)

### 7. Resumo de fechamento — turno nº 001

Outro exemplo de fechamento, referente a um turno diferente: fundo inicial de R$ 5,00, três vendas concluídas no total de R$ 150,76, sem suprimentos ou sangrias e saldo final de **R$ 155,76**.

![Resumo do turno nº 001 com três vendas e saldo final de R$ 155,76](Docs/resumo-fechamento-caixa.png)

## Limitações e Evolução

- O comprovante é não fiscal; o sistema não processa pagamentos online nem possui integração comprovada com balanças ou ESC/POS. A impressão usa o recurso disponível no sistema operacional.
- CPF/CNPJ do consumidor é opcional. A interface verifica se o documento tem 11 ou 14 dígitos; não verifica dígitos de controle nem consulta bases cadastrais externas.
- Registros legados podem não possuir identificação de operador ou dados históricos dos produtos; as migrations não inventam essas informações.
- A versão publicada v1.0.0 é desktop. A versão web em desenvolvimento (0.4.0) inclui autenticação, catálogo, abertura, carrinho, venda transacional, pagamentos, troco, estoque, sangria, suprimento, extrato e fechamento de caixa com conferência física. Histórico e cancelamento de vendas, relatórios e impressão web ainda estão pendentes.
- Antes do uso operacional, valide as migrations, instalação, impressão, concorrência, restauração de backup, proteção de dados e autenticação em ambiente controlado.

## Autor

**Robedson Saint Phard** — Bacharel em Ciência da Computação.

[Perfil no GitHub](https://github.com/SAINTPHARD)

## Licença

Este projeto é distribuído sob a **Licença MIT (MIT License)**.

Copyright (c) 2026 Robedson Saint Phard.

A licença permite usar, copiar, modificar, distribuir, sublicenciar e comercializar o software, inclusive para fins comerciais, desde que o aviso de direitos autorais e o texto da licença sejam mantidos nas cópias ou em partes substanciais do software. O software é fornecido sem garantias, nos termos da licença.

Consulte o texto integral em [LICENSE](LICENSE). As dependências e os componentes de terceiros permanecem sujeitos às respectivas licenças.

## Desenvolvimento da versão web

O Nexo PDV Web 0.4.0 está em desenvolvimento na branch `feat/nexo-web`. A API REST e o terminal React reutilizam o PostgreSQL local, o `CaixaService` e o `VendaService`. O desktop continua sendo o modo padrão.

A finalização grava a venda e seus itens, calcula o troco no servidor e baixa o estoque na mesma transação. Uma chave única persistida permite recuperar uma confirmação recebida com atraso sem duplicar a venda. Dinheiro, PIX, débito e crédito são registros manuais; não há integração automática com bancos ou adquirentes.

A gestão do caixa utiliza o mesmo `CaixaService` do desktop para gravar sangrias e suprimentos, consultar o extrato, separar vendas por forma de pagamento e fechar o turno com contagem e divergência. O saldo físico considera apenas dinheiro; PIX e cartões ficam no total de vendas. A conferência é revalidada sob bloqueio antes de encerrar e chaves persistentes impedem duplicidade de movimentações e fechamento.

**Importante:** esta branch aplica as migrations V9 e V10. Utilize um banco separado (por exemplo, `nexo_db_web_test`); não conecte o instalador v1.0.0 nem o código web 0.3.0 a uma base migrada pela versão 0.4.0. O instalador publicado e a tag v1.0.0 permanecem inalterados.

![Fechamento do turno 2: saldo previsto R$ 70,98, contado R$ 70,00 e diferença de -R$ 0,98](Docs/web/fechamento-caixa-0.4.0.png)

Captura real da homologação 0.4.0: quatro vendas totalizando R$ 27,45, dois suprimentos (R$ 25,00) e uma sangria (R$ 15,00). O saldo físico previsto foi R$ 70,98 e o operador registrou R$ 70,00, com falta de R$ 0,98. Veja também a [gestão de movimentações](Docs/web/gestao-caixa-0.4.0.png), a [conferência antes do fechamento](Docs/web/conferencia-caixa-0.4.0.png) e a [versão móvel](Docs/web/fechamento-mobile-0.4.0.png).

- [Captura histórica da tela de pagamento (0.3.0)](Docs/web/pagamento-dinheiro-0.3.0.png)
- [Guia de configuração, endpoints e homologação da versão web](Docs/WEB.md)
