# Nexo PDV Web — primeira etapa (0.1.0)

Esta branch inicia a migração web sem modificar a release desktop v1.0.0.
O modo desktop continua sendo o padrão. O modo web utiliza o mesmo Spring Boot,
as entidades, repositórios, PostgreSQL e Flyway existentes. A interface React
consulta produtos reais, sem dados simulados.

**Escopo:** autenticação, encerramento de sessão, identidade do operador e consulta
de produtos ativos por descrição ou código. Ainda não é uma frente de caixa
comercial completa: as operações de caixa, vendas, pagamentos, cancelamento e
movimentação de estoque não estão expostas nesta API.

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

Em outro PowerShell, na mesma raiz:

```powershell
cd frontend
npm ci
npm test
npm run dev
```

Abra http://127.0.0.1:5173. O Vite encaminha /api ao Spring Boot. Ao escanear
um código de barras, o leitor deve estar configurado para envio do código
seguido de Enter. A busca prioriza resultados exatos; lista até 50 produtos ativos.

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
| POST | /api/v1/logout | CSRF | 204 |

O login recebe application/x-www-form-urlencoded (username e password).
POSTs exigem o token CSRF recuperado de /csrf; obtenha outro token após login e
logout. A sessão HTTP é separada da sessão global do desktop, usa cookie HttpOnly,
SameSite=Strict e expira após 30 minutos de inatividade. A conta é revalidada
nas consultas. A API não serializa entidades com senhas nem expõe endpoints
de escrita de vendas. Não habilite acesso remoto antes de configurar HTTPS,
limites de tentativas de login e uma política de segurança apropriada.

## Homologação antes de operar

1. Execute os testes Java com `.\mvnw.cmd test` e confira também os testes
   de integração existentes com PostgreSQL.
2. No React, rode `npm ci`, `npm test`, `npm run build` e `npm audit`.
3. Com banco de teste, confirme login válido, inválido, conta desativada, logout,
   rejeição de chamadas não autenticadas e POST sem CSRF.
4. Confira preços e estoque contra o desktop e busque um código real.
5. Desconecte a internet com o servidor e PostgreSQL locais ligados;
   confirme que as consultas continuam funcionando.
6. Confirme que o modo desktop abre e executa a homologação original.

## Validação realizada em 22/12/2026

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

Adaptar CaixaService e VendaService para receber a identidade autenticada
explicitamente, sem usar a sessão global do desktop. Implementar abertura de
caixa, carrinho e finalização transacional de venda, com valores calculados no
servidor, validação de estoque, auditoria e idempotência. Depois: pagamentos,
fechamento, histórico, impressão, backup e empacotamento local.
