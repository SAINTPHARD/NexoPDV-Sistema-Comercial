# Nexo PDV Web — gestão do caixa (0.4.0)

Esta branch inicia a migração web sem modificar a release desktop v1.0.0.
O modo desktop continua sendo o padrão. O modo web utiliza o mesmo Spring Boot,
as entidades, repositórios, PostgreSQL e Flyway existentes. A interface React
consulta produtos reais, sem dados simulados.

**Escopo:** autenticação, identidade do operador, catálogo, abertura de caixa
persistida no PostgreSQL, carrinho temporário na sessão HTTP, finalização
transacional, registro manual de pagamentos em dinheiro, PIX, débito e crédito,
troco calculado no servidor, baixa automática de estoque, sangria, suprimento,
extrato financeiro do turno e fechamento com conferência física e divergência.
Histórico e relatórios de vendas e caixa estão disponíveis na API; cancelamento
de vendas registradas e impressão ainda não estão expostos. Não há processamento
de pagamentos externos nem emissão fiscal.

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

A versão 0.4.0 reutiliza o CaixaService nas movimentações e no fechamento,
com o ID do operador autenticado, sem modificar a sessão global JavaFX.
A migration V10 registra a chave de operação por turno e a chave/revisão de
fechamento; os campos novos são nulos nos registros desktop e legados. Venda,
movimentação e fechamento usam o mesmo bloqueio do turno no banco. A revisão
da prévia é recalculada sob bloqueio; qualquer alteração nos totais ou
movimentações invalida a conferência. O valor contado é persistido junto do
saldo previsto, diferença e operador de fechamento.

## Arquitetura local

```text
Navegador (React) -> HTTP local /api/v1 -> Spring Boot -> PostgreSQL local
                                            |
                                          Flyway
```

Sem servidor externo, CDN, serviço pago ou autenticação de terceiros. Depois de
instalar dependências e gerar os artefatos, a execução no mesmo computador não
precisa de internet. A API usa 127.0.0.1:8080 por padrão, não a rede da loja.
O frontend é um PWA e armazena os arquivos estáticos, produtos ativos já
consultados e vendas offline pendentes no dispositivo. O catálogo pode ser
consultado sem conexão e uma tentativa de finalização sem resposta de rede fica
na fila local com a mesma chave UUID da V9 para sincronização posterior. A
alteração de carrinho e a validação de estoque continuam dependendo da API e da
sessão HTTP; não é possível iniciar nem compor um novo carrinho offline.
Ao abrir a Frente de Caixa autenticada, a fila é lida do IndexedDB e sincroniza
automaticamente quando o navegador informa conexão, além do botão manual. Uma
única sincronização por operador é executada de cada vez. A tela bloqueia novas
vendas enquanto existir tentativa pendente, erro local ou fila que não possa ser
lida com segurança.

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

**Não utilize a base da release v1.0.0.** V9 e V10 alteram o schema;
o instalador publicado não conhece essas migrations. O código web 0.3.0 também
não conhece V10. Não faça downgrade da base. Use `nexo_db_web_test` ou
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
8. Antes do POST, a interface persiste a chave e o payload no sessionStorage e
   no IndexedDB. Se a resposta se perder ou a aba fechar durante a requisição,
   não cobre novamente. Ao sincronizar, consulta primeiro a confirmação persistida do
   mesmo operador; só após 404 envia novamente o payload original com a mesma
   UUID. HTTP 400/409 permanece para conferência; 401/403 exige corrigir a
   sessão/CSRF; 5xx e falhas de rede continuam pendentes porque o commit pode
   ter ocorrido. Recarregar a tela não apaga a fila. Não limpe os dados do
   navegador enquanto houver tentativa. Se a confirmação existente divergir do
   payload, não faça outra cobrança e reconcilie pelo histórico.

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
confirmadas e suas chaves ficam no PostgreSQL. O fechamento da versão 0.4.0
é persistido na mesma tabela do desktop. Teste também as movimentações
e a contagem exclusivamente na base descartável.

## Gestão do caixa — versão 0.4.0

1. Com o turno aberto, acesse **Gestão do caixa**. A tela mostra saldo físico
   esperado, total de vendas de todas as formas, suprimentos, sangrias e extrato.
2. Selecione Sangria (retirada) ou Suprimento (entrada), informe valor positivo
   com até duas casas decimais e, opcionalmente, o motivo (até 500 caracteres).
   Registre somente o dinheiro efetivamente movimentado. O servidor rejeita
   sangria que exceda o saldo físico esperado. Data, turno e operador vêm do servidor.
3. Para fechar, finalize ou descarte o carrinho da sessão e abra **Fechamento**.
   O saldo previsto é fundo inicial + total das vendas em dinheiro (já líquido
   do troco) + suprimentos − sangrias. PIX e cartões não entram no saldo físico.
4. Conte a gaveta, informe o valor efetivamente contado (inclusive zero) e
   confirme a conferência. A diferença é contado − previsto; falta é negativa,
   sobra é positiva. A prévia é revalidada no servidor e, se uma nova venda
   ou movimentação ocorrer, será necessário conferir novamente. O turno
   fechado não aceita novas vendas nem movimentações.
5. O extrato e o fechamento registrado podem ser consultados após a recarga.
   Se o navegador perder a resposta, não repita a retirada, entrada ou contagem
   física como se fosse uma nova operação: clique em **Repetir registro de caixa**.
   A tentativa mantém a mesma chave e dados na mesma aba (sessionStorage).
   Reentre com o mesmo operador se houver expiração de sessão. Se perder a
   referência ao fechar a aba, confira o extrato/fechamento antes de novo registro.
6. Volte à frente de caixa para iniciar outro turno. Carrinhos de outras sessões
   não são reservas de estoque e ficam desatualizados após fechamento; a API
   recusa finalização do turno antigo. Este piloto pressupõe um único caixa
   físico. A confirmação de fechamento não é documento fiscal; ainda não
   existe impressão web, controle de múltiplos caixas ou conciliação bancária.

### Gestão de movimentações — captura de homologação 0.4.0

![Turno 2 aberto com saldo R$ 65,98, quatro vendas, suprimento de R$ 20,00 e sangria de R$ 15,00](web/gestao-caixa-0.4.0.png)

Tela real após registrar um suprimento de R$ 20,00 e uma sangria de R$ 15,00.
As quatro vendas totalizam R$ 27,45, mas apenas R$ 10,98 em dinheiro integram
o saldo previsto de R$ 65,98. O extrato contém os dois movimentos registrados.

### Conferência física antes da confirmação

![Turno 2 aberto, saldo esperado R$ 70,98, contado R$ 70,00, diferença estimada -R$ 0,98](web/conferencia-caixa-0.4.0.png)

Após outro suprimento de R$ 5,00, a prévia anterior foi rejeitada e a tela
atualizada. O saldo passou a R$ 70,98; com R$ 70,00 efetivamente contados
na simulação, a falta estimada é R$ 0,98.

### Fechamento registrado

![Turno 2 fechado, quatro vendas, saldo previsto R$ 70,98, contado R$ 70,00 e diferença -R$ 0,98](web/fechamento-caixa-0.4.0.png)

Confirmação persistida, recuperada após repetição da tentativa de fechamento.
O extrato tem três movimentos, dois suprimentos totalizando R$ 25,00 e uma
sangria de R$ 15,00. [Ver a mesma confirmação em viewport móvel de 390 px](web/fechamento-mobile-0.4.0.png).
Dados de homologação, não vendas reais de uma loja.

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
| GET | /api/v1/produtos?q=...&status=ATIVOS | ADMIN ou OPERADOR | Produtos ativos (padrão; máximo de 50) |
| GET | /api/v1/produtos?q=...&status=INATIVOS | ADMIN | Produtos inativos (máximo de 100) |
| GET | /api/v1/produtos?q=...&status=TODOS | ADMIN | Produtos ativos e inativos (máximo de 100) |
| POST | /api/v1/produtos | ADMIN + CSRF | 201: produto criado |
| PUT | /api/v1/produtos/{id} | ADMIN + CSRF | Produto atualizado |
| PATCH | /api/v1/produtos/{id}/estoque | ADMIN + CSRF | Estoque reposto |
| PATCH | /api/v1/produtos/{id}/status | ADMIN + CSRF | Status atualizado |
| GET | /api/v1/caixa | Autenticado | Estado atual e dados do turno |
| POST | /api/v1/caixa/abertura | Autenticado + CSRF | 201: turno aberto |
| GET | /api/v1/caixa/resumo | ADMIN ou OPERADOR | Atual ou último turno fechado; 404 sem turno |
| GET | /api/v1/caixa/{turno}/resumo | ADMIN ou OPERADOR | Resumo do turno solicitado |
| POST | /api/v1/caixa/{turno}/movimentacoes | Autenticado + CSRF | 200: movimento registrado ou replay |
| POST | /api/v1/caixa/{turno}/fechamento | Autenticado + CSRF | 200: turno fechado ou replay |
| GET | /api/v1/carrinho | Autenticado | Rascunho, turno, versão, chaveFinalizacao, itens e total |
| POST | /api/v1/carrinho/itens | Autenticado + CSRF | Rascunho atualizado |
| DELETE | /api/v1/carrinho/itens/{numero}?versao=... | Autenticado + CSRF | Rascunho atualizado |
| DELETE | /api/v1/carrinho?versao=... | Autenticado + CSRF | Rascunho vazio |
| POST | /api/v1/vendas/finalizacao | Autenticado + CSRF | 200: venda registrada ou confirmação original |
| GET | /api/v1/vendas/finalizacao/{chave} | Operador da venda | 200: confirmação persistida; 404 se não encontrada |
| GET | /api/v1/vendas?vendaId=...&inicio=AAAA-MM-DD&fim=AAAA-MM-DD | ADMIN ou OPERADOR | Até 50 vendas; OPERADOR vê apenas as próprias |
| GET | /api/v1/relatorios/vendas-caixa?inicio=AAAA-MM-DD&fim=AAAA-MM-DD | ADMIN ou OPERADOR | Agregados de vendas e movimentações; OPERADOR vê apenas os próprios registros |
| POST | /api/v1/logout | CSRF | 204 |

O login recebe application/x-www-form-urlencoded (username e password).
POSTs, PUTs, PATCHes e DELETEs exigem o token CSRF recuperado de /csrf; obtenha outro token após login e
logout. A sessão HTTP é separada da sessão global do desktop, usa cookie HttpOnly,
SameSite=Strict e expira após 30 minutos de inatividade. A conta é revalidada
em cada operação. A API não serializa entidades com senhas. Não habilite acesso remoto antes de configurar HTTPS,
limites de tentativas de login e uma política de segurança apropriada.

### Corpos JSON de operação

Abertura (identidade extraída da sessão; não há ID de operador no contrato):

```json
{"valorInicial":"50,00"}
```

Movimentação em dinheiro no turno indicado no caminho (UUID gerado pelo
cliente para uma única tentativa):

```json
{"chave":"dcbe2065-66d0-495f-a07c-f74b0baf9dd0","tipo":"SANGRIA","valor":"15,00","observacao":"Retirada para cofre"}
```

A chave é única por turno. Repetir chave, operador, tipo, valor e observação
retorna o mesmo movimento; uma alteração é rejeitada. Para fechar, use uma
nova chave e a versão SHA-256 fornecida em GET /caixa/{turno}/resumo:

```json
{"chave":"a14b910a-86c6-4631-b126-af962ac78db5","versao":"<versão de 64 caracteres retornada pela API>","valorContado":"70,00"}
```

A API retorna os totais por forma, movimentos, saldo previsto, contagem,
diferença, operadores e estado do turno. A versão é calculada no servidor;
não é um segredo nem pode ser escolhida pelo cliente. O mesmo operador pode
repetir o fechamento, com os mesmos dados, sem fechar um novo turno.
Usuários ADMIN e OPERADOR autenticados consultam os turnos da única loja;
não há isolamento por loja ou gaveta nesta versão.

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

A sincronização offline consulta primeiro GET /vendas/finalizacao/{chave} e
compara chave, turno, versão, forma e valor pago. Uma confirmação correspondente
remove a linha local sem novo POST. Um 404 é seguido de POST com o mesmo payload
imutável; qualquer falha mantém a fila. HTTP 5xx permanece PENDENTE por poder
ocorrer após o commit. Outros erros HTTP ficam como ERRO e são visíveis na tela.
HTTP 400/409 só volta a consultar a chave, sem repetir automaticamente o POST.
ERRO não significa que a venda foi apagada nem autoriza nova cobrança.
Sincronizações automáticas e manuais concorrentes são
coalescidas por operador. Se o backend confirmar, mas o IndexedDB falhar ao
remover a linha, o sistema avisa que o resultado é incerto localmente e mantém
a mesma chave para nova consulta.

O IndexedDB é armazenamento local do navegador, não é protegido contra edição
manual nem contra perda dos dados do perfil/dispositivo. O backend aplica suas
validações comerciais, mas não recebe uma intenção assinada antes da primeira
finalização e não consegue provar qual payload local o operador viu antes do
envio. Não edite nem limpe a fila; conflitos precisam de reconciliação.

Limite de reconciliação: a consulta de confirmação do backend é restrita ao
operador autenticado e não oferece busca administrativa por UUID. Se uma chave
local tiver sido alterada, pertencer a outro operador ou retornar conflito sem
uma confirmação consultável, a fila fica bloqueada para conferência manual no
histórico/desktop. Não há suporte para transferir ou corrigir esse registro
automaticamente.

Não envie preço ou subtotal: os valores vêm do produto persistido no banco.
A versão do rascunho é incrementada a cada mutação; em caso de HTTP 409,
consulte o caixa e o carrinho novamente antes de alterar. HTTP 400 indica
entrada inválida; 401 sessão inválida; 403 autorização/CSRF; 409 conflito de
estado, turno, versão, preços, chave de finalização ou disponibilidade de estoque. O 409 de estoque não
altera as linhas já existentes. O limite temporário é de 500 linhas.

Respostas de erro da API web usam JSON com `timestamp` (ISO 8601), `status`,
`error` (nome HTTP), `message` e `fields`. `fields` é um objeto vazio quando
o erro não está ligado a campos; erros de validação incluem nele os nomes e
mensagens dos campos inválidos. O mesmo formato vale para autenticação,
permissão e rejeição de CSRF.

O histórico filtra por identificador exato e por datas inclusivas; os filtros
e o limite de 50 registros são aplicados no servidor. ADMIN consulta todas as
vendas; OPERADOR consulta somente vendas associadas ao próprio usuário. A
resposta contém dados comerciais e itens persistidos, sem CPF do cliente nem
nome ou identificador do operador.

O relatório web exige as datas inicial e final, inclusivas. No servidor, usa
vendas concluídas para calcular faturamento, quantidade, ticket médio, formas
de pagamento e os dez produtos de maior faturamento. Também agrupa suprimentos
e sangrias persistidos por tipo, com quantidade e total. ADMIN consulta todos
os registros; OPERADOR consulta vendas e movimentações associadas ao próprio
usuário. O resumo de caixa não representa saldo físico nem conciliação do
turno. A tela não exporta arquivos.

O cancelamento de uma venda persistida permanece indisponível. No desktop, F4
remove o último item do rascunho e F8 limpa o rascunho antes da finalização.
Embora itens tenham um indicador legado `cancelado`, não existe operação de
domínio que reverta estoque e caixa, registre auditoria e defina o tratamento
de pagamentos externos; esse fluxo precisa de decisão antes de ser exposto.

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
9. Valide suprimento, sangria dentro do saldo e sangria excessiva; confira
   as formas de pagamento, saldo esperado, extrato e operadores.
10. Feche com contagem igual, inferior e superior ao saldo em turnos de teste.
    Tente fechar com carrinho pendente e com prévia obsoleta; repita a chave
    de movimentação/fechamento e confira ausência de duplicidade.
11. Confirme que o modo desktop desta branch abre e executa a homologação original.

## Validação da 0.4.0 — 23/12/2026

Ambiente Linux descartável, Java 25, PostgreSQL 18.3 e Node 24:
- Java: 63 testes registrados, 62 aprovados, 0 falhas, 0 erros, 1 ignorado
  (DPAPI exclusivo do Windows). JAR empacotado. Base limpa e upgrade V6–V10
  validados, preservando vendas e movimentações legadas.
- Backend: vendas em dinheiro separadas das demais formas, contagem com falta
  e sem divergência, sangria excessiva e valores inválidos rejeitados,
  revisão obsoleta por movimento ou venda rejeitada, replay com chave e
  operador verificados, fechamento bloqueado por rascunho da sessão.
- Concorrência real no PostgreSQL: uma movimentação por chave, uma única
  sangria quando duas disputam o saldo, fechamento versus venda ou
  movimento, e duas confirmações concorrentes do mesmo fechamento.
- React: 14 testes aprovados e build de produção concluído.
- Chromium + HTTP + JAR + PostgreSQL: autenticação, CSRF, venda nas quatro
  formas, troco R$ 9,02, suprimento e sangria, resposta perdida após commit
  e replay após recarga (movimento e fechamento), prévia obsoleta, fechamento
  com falta de R$ 0,98, consulta posterior e abertura de novo turno.
- Consulta JDBC independente: 4 vendas (R$ 27,45), troco R$ 9,02; 3 movimentos
  com 3 chaves distintas; fundo R$ 50,00, previsto R$ 70,98, contado R$ 70,00,
  divergência -R$ 0,98 e chave de fechamento persistida. Estoque de leite 95.
- Inspeção visual das quatro capturas, viewport desktop 1440 px e móvel
  390 px, sem overflow horizontal da página. Extrato móvel com valores,
  observações, data e operador legíveis. Sem GitHub Actions ou serviço pago.
- Pendente: homologação Windows/DPAPI e desconexão física da internet;
  teste com gaveta, leitor e maquininha reais; validação comercial/fiscal.
  O modo web nesta fase pressupõe um caixa físico e não é emissão fiscal.

## Histórico: validação da 0.3.0 — 23/12/2026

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

A área administrativa web permite cadastrar, editar, repor estoque, filtrar
produtos ativos/inativos e alterar o status. Próximos itens incluem cancelamento
seguro de vendas, impressão de comprovantes não fiscais, backup e empacotamento
local. Manter as regras compartilhadas entre desktop e web e homologar o
conjunto em Windows, primeiro com uma base descartável.
