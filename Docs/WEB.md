# Nexo PDV Web — finalização de vendas (0.3.0)

Esta branch inicia a migração web sem modificar a release desktop v1.0.0.
O modo desktop continua sendo o padrão. O modo web utiliza o mesmo Spring Boot,
as entidades, repositórios, PostgreSQL e Flyway existentes. A interface React
consulta produtos reais, sem dados simulados.

**Escopo:** autenticação, identidade do operador, catálogo, abertura de caixa
persistida no PostgreSQL, carrinho temporário na sessão HTTP, finalização
transacional, registro manual de pagamentos em dinheiro, PIX, débito e crédito,
troco calculado no servidor e baixa automática de estoque. Fechamento de caixa,
sangria, suprimento, cancelamento de vendas registradas, histórico e impressão
ainda não estão expostos nesta API. Não há processamento de pagamentos externos
nem emissão fiscal.

As regras compartilhadas de composição de itens estão em RegrasItemVenda,
usadas pelo JavaFX, pela API web e pelo VendaService (precisão e cálculo).
A abertura reaproveita CaixaService com identidade explícita do operador HTTP,
sem definir o usuário global do desktop. O índice único já existente no banco
protege a abertura simultânea de dois turnos. A finalização reaproveita o
VendaService: valida operador, turno, versão do carrinho, preços vigentes,
pagamento e disponibilidade sob bloqueio de registros. A venda e seus itens
são persistidos junto da baixa de estoque em uma única transação. Se uma
validação falhar, nenhuma baixa ou venda parcial permanece.

A migration V9 adiciona uma chave UUID única de finalização e a versão do
carrinho à venda. Vendas desktop e legadas mantêm esses campos nulos. Repetir
a mesma finalização, com os mesmos dados e operador, recupera o registro
original, inclusive após fechar o turno. A versão do carrinho não autoriza
alterações de preço pelo cliente.

## Arquitetura local

```text
Navegador (React) -> HTTP local /api/v1 -> Spring Boot -> PostgreSQL local
                                            |
                                          Flyway
```

Sem servidor externo, CDN, serviço pago ou autenticação de terceiros. Depois de
instalar dependências e gerar os artefatos, a execução no mesmo computador não
precisa de internet. A API usa 127.0.0.1:8080 por padrão, não a rede da loja.
Não é um PWA que funciona com o servidor local desligado.

## Pré-requisitos

- JDK 25 e Maven Wrapper do repositório.
- Node.js 22.12+ (preferencialmente Node 24 LTS) e npm.
- PostgreSQL local; use **um banco de homologação separado** da base comercial.
- Uma conta Nexo ativa e com senha BCrypt, sem redefinição pendente. As contas
  iniciais podem ser configuradas no assistente do desktop; ou use as variáveis
  de provisionamento existentes NEXO_ADMIN_INITIAL_PASSWORD e
  NEXO_OPERATOR_INITIAL_PASSWORD (senhas diferentes, fortes, pelo menos 12
  caracteres e até 72 bytes). Não coloque senhas reais no Git.

## Executar em desenvolvimento (Windows / PowerShell)

Na raiz do projeto, configure as variáveis DB_URL, DB_USERNAME e DB_PASSWORD
para um banco de homologação já criado. Por exemplo:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/nexo_db_web_test"
$env:DB_USERNAME = "postgres"
$cred = Get-Credential -UserName $env:DB_USERNAME -Message "Informe a senha do PostgreSQL"
$env:DB_PASSWORD = $cred.GetNetworkCredential().Password
.\mvnw.cmd clean package -DskipTests
java -jar target/system-0.0.1-SNAPSHOT.jar --web
```

O modo web usa as variáveis de ambiente, não a configuração DPAPI do desktop.
A inicialização aplica as migrations existentes à base configurada. Confira
o ambiente e faça backup antes de iniciar contra uma base que contenha dados.

**Não utilize a base da release v1.0.0.** A V9 altera o schema e a versão
desktop publicada não conhece essa migration. Use `nexo_db_web_test` ou
outra base descartável e, se necessário, o desktop compilado desta mesma branch.
A release e sua tag não foram atualizadas.

Em outro PowerShell, na mesma raiz:

```powershell
cd frontend
npm ci
npm test
npm run dev
```

Abra http://127.0.0.1:5173. O Vite encaminha /api ao Spring Boot. Ao escanear
um código de barras, o leitor deve estar configurado para envio do código
seguido de Enter. A busca de catálogo prioriza resultados exatos; lista até
50 produtos ativos.

## Operar o terminal web

1. Entre com uma conta ativa e confira se já existe turno aberto. Se estiver
   fechado, informe o fundo de troco (inclusive zero) e clique em **Abrir caixa**.
   A abertura é gravada na mesma tabela de caixa usada pelo desktop.
2. No campo de leitura, escaneie ou digite o código e pressione Enter. Aceita
   código direto, `3*codigo` e quantidade fracionária como `0,500*codigo`.
   Também é possível escolher um produto no catálogo e informar a quantidade.
3. O backend valida produto ativo, quantidade com até três casas decimais,
   preço, estoque acumulado e subtotal com arredondamento HALF_UP. Cada
   leitura gera uma linha; o total é a soma dos subtotais, como no desktop.
4. Remova uma linha ou limpe o carrinho com confirmação. A página pode ser
   recarregada mantendo o rascunho na sessão autenticada. Cada sessão tem seu
   próprio carrinho; sair ou expirar a sessão descarta os itens.
5. Caso outro terminal feche o turno, clique em **Atualizar**. Um carrinho
   vinculado ao turno anterior deve ser descartado explicitamente antes de
   iniciar outro. A API recusa mutações com turno ou versão desatualizados.

6. Clique em **Receber pagamento**. Escolha dinheiro, PIX, débito ou crédito.
   Em dinheiro, informe o valor recebido (igual ou superior ao total); a tela
   mostra uma estimativa de troco e o servidor calcula o valor definitivo.
   Para PIX e cartão, confirme na conta bancária ou maquininha que o valor
   exato foi recebido; só então marque a confirmação manual. O Nexo não
   inicia, consulta nem verifica essas transações.
7. Clique em **Confirmar venda**. Após o commit no PostgreSQL, a interface
   apresenta o identificador da venda, forma de pagamento, total recebido
   e troco; o carrinho é limpo e o catálogo atualizado. Clique em **Nova venda**
   para continuar. A confirmação é comercial, não fiscal. Não há impressão
   nem documento do consumidor no fluxo web atual.
8. Se a resposta se perder, não cobre novamente: a interface tenta recuperar
   a confirmação pela mesma chave. Se continuar pendente, atualize a mesma
   aba ou use **Verificar confirmação**. Volte a autenticar-se com o mesmo
   operador se a sessão expirar. Se necessário, use a opção **Repetir registro** para repetir o
   registro, que mantém a chave e os dados originais. A tentativa pendente
   fica no sessionStorage daquela aba; fechar a aba ou eliminar os dados do
   navegador pode perder essa referência. Se a chave não estiver disponível,
   confira o histórico de vendas usando o desktop compilado desta branch
   antes de registrar qualquer nova operação.

### Frente de caixa web — histórico da 0.2.0

![Frente de caixa web com turno aberto, fundo de R$ 50, catálogo e carrinho com duas linhas](web/frente-caixa-desktop.png)

Captura real da interface React 0.2.0, com fundo de troco de R$ 50,00, duas
linhas do produto de teste e total do rascunho de R$ 13,73. Nenhuma venda foi
registrada. Os produtos e o operador são da base descartável.
[Ver a captura em viewport móvel (390 px)](web/frente-caixa-mobile.png).

### Pagamento em dinheiro — versão 0.3.0

![Pagamento em dinheiro, duas unidades de leite, total de R$ 10,98, valor recebido de R$ 20,00 e troco estimado de R$ 9,02](web/pagamento-dinheiro-0.3.0.png)

Antes da confirmação, o estoque do leite mostra 100 unidades. O total do
carrinho é R$ 10,98 e o valor recebido informado é R$ 20,00.

### Venda registrada — versão 0.3.0

![Venda número 1 em dinheiro, total de R$ 10,98, recebido R$ 20,00, troco R$ 9,02, estoque 98 e carrinho vazio](web/venda-confirmada-0.3.0.png)

Após a confirmação, a venda nº 1 foi persistida, o troco confirmado é R$ 9,02,
o estoque passou de 100 para 98 unidades e o carrinho está vazio.
[Ver homologação do pagamento em débito no viewport móvel de 390 px](web/pagamento-mobile-0.3.0.png):
uma unidade de leite por R$ 5,49, com confirmação manual do recebimento
na máquina de cartão, antes de registrar a venda.

**Atenção:** a abertura e a venda são reais. Teste apenas em uma base descartável.
O carrinho não reserva estoque; os preços e o estoque são revalidados na
finalização. O rascunho não sobrevive à reinicialização do servidor, mas vendas
confirmadas e suas chaves ficam no PostgreSQL. Ainda não há fechamento de caixa
web: use o desktop compilado desta branch conectado à mesma base de homologação
ou descarte a base de testes ao concluir.

## Execução local sem Vite

Com as dependências instaladas, na raiz:

```powershell
cd frontend
npm ci
npm run build
cd ..
.\mvnw.cmd clean package -DskipTests
java -jar target/system-0.0.1-SNAPSHOT.jar --web
```

Abra http://127.0.0.1:8080. Mantenha a pasta frontend/dist ao lado da estrutura
do projeto e inicie o JAR na raiz; esta primeira versão ainda não empacota a
interface dentro do JAR. Após o primeiro build, para executar basta o JAR,
a pasta frontend/dist e PostgreSQL em funcionamento. Para iniciar o desktop,
execute o mesmo JAR sem a opção --web.

## Contrato HTTP v1

| Método | Endpoint | Acesso | Resposta |
| --- | --- | --- | --- |
| GET | /api/v1/csrf | Público | Nome do cabeçalho e token CSRF |
| POST | /api/v1/login | Público + CSRF | 204 ou 401 |
| GET | /api/v1/me | Autenticado | ID, nome, login e perfil |
| GET | /api/v1/produtos?q=... | Autenticado | Lista de produtos ativos |
| GET | /api/v1/caixa | Autenticado | Estado atual e dados do turno |
| POST | /api/v1/caixa/abertura | Autenticado + CSRF | 201: turno aberto |
| GET | /api/v1/carrinho | Autenticado | Rascunho, turno, versão, chaveFinalizacao, itens e total |
| POST | /api/v1/carrinho/itens | Autenticado + CSRF | Rascunho atualizado |
| DELETE | /api/v1/carrinho/itens/{numero}?versao=... | Autenticado + CSRF | Rascunho atualizado |
| DELETE | /api/v1/carrinho?versao=... | Autenticado + CSRF | Rascunho vazio |
| POST | /api/v1/vendas/finalizacao | Autenticado + CSRF | 200: venda registrada ou confirmação original |
| GET | /api/v1/vendas/finalizacao/{chave} | Operador da venda | 200: confirmação persistida; 404 se não encontrada |
| POST | /api/v1/logout | CSRF | 204 |

O login recebe application/x-www-form-urlencoded (username e password).
POSTs e DELETEs exigem o token CSRF recuperado de /csrf; obtenha outro token após login e
logout. A sessão HTTP é separada da sessão global do desktop, usa cookie HttpOnly,
SameSite=Strict e expira após 30 minutos de inatividade. A conta é revalidada
em cada operação. A API não serializa entidades com senhas. Não habilite acesso remoto antes de configurar HTTPS,
limites de tentativas de login e uma política de segurança apropriada.

### Corpos JSON de operação

Abertura (identidade extraída da sessão; não há ID de operador no contrato):

```json
{"valorInicial":"50,00"}
```

Inclusão por leitura ou seleção de produto (os IDs e versão devem ser os retornados
por GET /caixa e GET /carrinho, e os valores abaixo são apenas ilustrativos):

```json
{"caixaId":1,"versao":0,"entrada":"3*7891234567890"}
```

```json
{"caixaId":1,"versao":1,"produtoId":2,"quantidade":"0,500"}
```

Finalização (use a chaveFinalizacao, caixaId e versão do GET /carrinho,
sem enviar itens, preço ou total):

```json
{"chave":"7b63a310-0bb0-42d4-8058-f21dcbd83340","caixaId":1,"versao":2,"formaPagamento":"DINHEIRO","valorPago":"20,00","recebimentoConfirmado":true}
```

Formas aceitas: DINHEIRO, PIX, DEBITO, CREDITO. Para PIX e cartão, o valor
deve ser exatamente o total e o recebimento deve ser confirmado pelo operador
(`recebimentoConfirmado: true`). Para dinheiro, o valor recebido pode superar
o total. A resposta traz ID, chave, versão, caixa, operador, data/hora, status,
forma, total, valor pago, troco e itens persistidos. Uma repetição com a mesma
chave, operador e parâmetros recupera o mesmo registro sem nova baixa.
Consulte GET /vendas/finalizacao/{chave} para recuperar a confirmação inclusive
após reiniciar o servidor. Um 404 informa que a venda não foi localizada para
aquele operador naquele instante; não prova que um recebimento externo não
ocorreu. Não gere uma nova chave para repetir uma cobrança.

Não envie preço ou subtotal: os valores vêm do produto persistido no banco.
A versão do rascunho é incrementada a cada mutação; em caso de HTTP 409,
consulte o caixa e o carrinho novamente antes de alterar. HTTP 400 indica
entrada inválida; 401 sessão inválida; 403 autorização/CSRF; 409 conflito de
estado, turno, versão, preços, chave de finalização ou disponibilidade de estoque. O 409 de estoque não
altera as linhas já existentes. O limite temporário é de 500 linhas.

## Homologação antes de operar

1. Execute os testes Java com `.\mvnw.cmd test` e confira também os testes
   de integração existentes com PostgreSQL.
2. No React, rode `npm ci`, `npm test`, `npm run build` e `npm audit`.
3. Com banco de teste, confirme login válido, inválido, conta desativada, logout,
   rejeição de chamadas não autenticadas e POST sem CSRF.
4. Confira preços e estoque contra o desktop e busque um código real.
5. Abra um turno com fundo inicial, tente duplicá-lo, adicione produtos por
   código e seleção, confira subtotal e total, remova e limpe itens.
6. Confira a separação de carrinhos em sessões distintas, a recuperação após
   atualizar a página, a rejeição de estoque insuficiente, e a troca de turno.
7. Finalize dinheiro com valor exato e com troco, PIX, débito e crédito; rejeite
   valor insuficiente, valores divergentes e estoque insuficiente. Compare as
   vendas, itens, totais e baixas com o banco; repita a chave e simule perda
   da resposta após o commit. Confira a recuperação sem duplicidade.
8. Desconecte a internet com o servidor e PostgreSQL locais ligados; confirme
   abertura, carrinho e finalização em dinheiro. Pagamentos externos dependem
   da infraestrutura utilizada para recebê-los.
9. Confirme que o modo desktop desta branch abre e executa a homologação original.

## Validação da 0.3.0 — 23/12/2026

Ambiente Linux isolado, Java 25, PostgreSQL 18.3 e Node 24:
- Java: 53 testes registrados, 52 aprovados, 0 falhas, 0 erros, 1 ignorado
  (DPAPI exclusivo do Windows). Empacotamento do JAR e migrações de base
  limpa e upgrade V6–V9 aprovados.
- Testes de integração PostgreSQL: troco e pagamentos exatos, rollback integral
  para falha de pagamento ou estoque, preço alterado, turno encerrado,
  confirmação manual exigida e isolamento de operador. Concorrência de
  solicitações com a mesma chave produziu uma venda; concorrência disputando
  a última unidade do produto permitiu somente uma venda.
- Frontend React: 10 testes aprovados; build de produção concluído.
- Chromium + API + PostgreSQL reais: dinheiro (troco R$ 9,02), PIX, débito
  e crédito registrados; simulação de resposta perdida após commit com
  recuperação após recarga, repetição sem duplicidade e recuperação após
  reinício do JAR com nova sessão do mesmo operador.
- Banco de homologação do teste ponta a ponta: 4 vendas, 4 chaves distintas,
  4 itens, total R$ 27,45, troco acumulado R$ 9,02 e estoque de leite 95
  (inicial 100). Requisições sem CSRF e consultas para outro operador
  foram rejeitadas; pagamento insuficiente preservou o carrinho.
- Capturas reais desktop e mobile verificadas; no viewport móvel de 390 px,
  não houve overflow horizontal. Sem GitHub Actions nem serviço pago.
- Pendente: homologação Windows/DPAPI, desconexão física da internet,
  operação com leitor e maquininha físicos e validação comercial/fiscal.

## Histórico: validação da 0.2.0 — 23/12/2026

Ambiente descartável Linux com PostgreSQL 18.3, Java 25 e Node 24.
- Suíte Java (incluindo migração e backend desktop): 45 testes registrados,
  44 aprovados, zero falhas, um ignorado por ser exclusivo do Windows (DPAPI).
  O teste de upgrade V6–V8 foi habilitado. A concorrência de duas aberturas
  simultâneas foi exercitada no banco real e apenas uma foi aceita.
- React: 6 testes aprovados e build de produção concluído.
- Teste HTTP com JAR, React servido e PostgreSQL real: bloqueio anônimo e CSRF,
  fundo inicial inválido/negativo, abertura persistida e auditada, duplicidade
  rejeitada, carrinhos separados, multiplicação, fracionamento, preço
  determinado pelo banco, versão desatualizada, estoque acumulado, remoção,
  limpeza e logout. O banco manteve zero vendas, zero itens de venda e um
  turno aberto; estoque inalterado.
- Chromium headless com o backend real: login, abertura, leitura, foco de
  retorno do leitor, recarga mantendo o carrinho, inclusão por seleção,
  remoção, limpeza e logout. Nenhum erro JavaScript; inspeção visual em
  viewports 1440 × 900 e 390 × 844, sem overflow horizontal do documento.
- Pendente: homologação em navegador Windows, desconexão física da internet,
  teste DPAPI e leitor físico de código de barras.

## Histórico: validação da 0.1.0 em 22/12/2026

Ambiente de testes Linux isolado: Java 25, Spring Boot 4.2.0, PostgreSQL 18.3,
Node 24, React 19.3.1 e Vite 8.4.5.

- Maven: compilação e empacotamento do JAR concluídos.
- Suíte Java completa: 34 testes registrados, 33 aprovados, 0 falhas e 1 ignorado
  por ser exclusivo do Windows (DPAPI); upgrade Flyway V6–V8 habilitado.
- Frontend: 4 testes aprovados, build de produção concluído e auditoria npm
  sem vulnerabilidades reportadas naquele momento.
- Teste HTTP real: JAR em modo web + PostgreSQL local novo + React compilado.
  Confirmados HTML e JavaScript servidos, acesso anônimo bloqueado, CSRF,
  login, identidade sem senha, catálogo com os produtos de teste das migrations,
  busca por código exato e logout com sessão invalidada.

Os testes usaram bancos descartáveis, não a base comercial. A inspeção visual
em navegador Windows, a execução efetivamente desconectada da internet e o
teste DPAPI no Windows permanecem como itens de homologação local.

## Próximo incremento

Implementar movimentações de caixa (sangria e suprimento), fechamento de
turno com conferência do dinheiro físico, histórico e cancelamento de vendas,
relatórios, impressão de comprovante não fiscal, backup e empacotamento local.
Manter as regras compartilhadas entre desktop e web e homologar o conjunto
em Windows, primeiro com uma base descartável.
