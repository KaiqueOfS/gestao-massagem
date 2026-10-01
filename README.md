# Terapia

Sistema de gestão para terapeuta autônoma: agenda, clientes, prontuário, plano
terapêutico e faturamento — com assistência opcional de IA no registro clínico.

A regra que orienta o produto:

> **A IA sugere. A terapeuta decide.**

Nenhum endpoint de IA grava qualquer coisa. A sugestão aparece na tela em um
bloco identificado, e só entra no prontuário ou no plano quando a terapeuta
clica em "Usar" — acrescentada ao que ela já escreveu, nunca por cima — e continua
editável antes de salvar. Cada uso pode ser desfeito enquanto o campo não foi
editado depois; se foi, desfazer é recusado para não apagar o texto dela.

---

## Sumário

- [Estrutura](#estrutura)
- [Stack](#stack)
- [Como rodar localmente](#como-rodar-localmente)
- [Variáveis de ambiente](#variáveis-de-ambiente)
- [Banco de dados e migrations](#banco-de-dados-e-migrations)
- [Testes](#testes)
- [Arquitetura](#arquitetura)
- [Design System](#design-system)
- [API](#api)
- [Segurança](#segurança)
- [Assistência por IA](#assistência-por-ia)
- [Deploy](#deploy)
- [Limitações conhecidas](#limitações-conhecidas)

---

## Estrutura

```
Terapia/
├── terapiaAPI/          Backend — Java 21 + Spring Boot 4.1
│   ├── src/main/java/com/terapia/api/
│   │   ├── agendamentos/   Agenda: criação, status, conflito de horário
│   │   ├── auth/           Login, refresh token, bloqueio por tentativas
│   │   ├── clientes/       Cadastro e situação (ativo/inativo)
│   │   ├── common/         Tratamento de erros e health check
│   │   ├── config/         Spring Security e CORS
│   │   ├── dashboard/      Resumo do dia e da semana
│   │   ├── faturamento/    Pacotes e lançamentos
│   │   ├── ia/             Integração de IA (Groq ou Anthropic, por IA_PROVEDOR)
│   │   ├── planos/         Plano terapêutico
│   │   ├── prontuarios/    Ficha clínica por sessão
│   │   └── usuario/        Usuária única e bootstrap inicial
│   ├── src/main/resources/db/migration/   Migrations Flyway (V1–V14)
│   ├── docker/initdb/      Cria o banco de testes na primeira subida
│   └── docker-compose.yml  Postgres 16 na porta 5433
└── frontend/            Frontend — React 18 + TypeScript + Vite
    └── src/
        ├── auth/        Contexto de sessão e tela de login
        ├── components/  Design system em componentes
        ├── lib/         Cliente HTTP, tipos, formatação
        ├── pages/       Uma pasta por tela, `partes/` para formulários
        └── styles/      Tokens, base, componentes, layout
```

## Stack

| Camada    | Tecnologia                                    |
| --------- | --------------------------------------------- |
| Backend   | Java 21, Spring Boot 4.1, Spring Security, JPA |
| Banco     | PostgreSQL 16, migrations com Flyway           |
| Auth      | JWT (JJWT 0.12) + refresh token opaco no banco |
| Frontend  | React 18, TypeScript 5.7, Vite 6, React Router |
| Testes    | JUnit 5 + MockMvc (backend), Vitest + Testing Library (frontend) |
| IA        | Groq (gpt-oss-120b) ou Claude API, opcional    |

Não há biblioteca de UI nem de data fetching no frontend: a identidade visual é
própria e o volume de telas não justifica a dependência.

---

## Como rodar localmente

### Pré-requisitos

- JDK 21
- Node 20+
- Docker (para o Postgres)

### 1. Banco

```bash
cd terapiaAPI
docker compose up -d
```

Sobe o Postgres em `localhost:5433` com o banco `terapia` e, na **primeira**
criação do volume, também o banco `terapia_test` usado pelos testes.

Se o volume já existia antes deste script, crie o banco de testes uma vez:

```bash
docker exec terapia-postgres psql -U terapia -d postgres -c "CREATE DATABASE terapia_test OWNER terapia;"
```

### 2. Backend

Na primeira execução, crie a conta da terapeuta por variáveis de ambiente. O
`UsuarioBootstrapRunner` só age quando a tabela `usuarios` está vazia — a senha
nunca fica em migration nem no repositório.

```bash
cd terapiaAPI
ADMIN_BOOTSTRAP_EMAIL="voce@exemplo.com" \
ADMIN_BOOTSTRAP_PASSWORD="uma-senha-forte" \
ADMIN_BOOTSTRAP_NOME="Seu Nome" \
./mvnw spring-boot:run
```

Nas execuções seguintes, apenas `./mvnw spring-boot:run`.

A API sobe em `http://localhost:8082`. Verifique com:

```bash
curl http://localhost:8082/api/health
```

### 3. Frontend

```bash
cd frontend
npm install
npm run dev
```

A interface sobe em `http://localhost:5173` e fala com a API em 8082 (ajuste
com `VITE_API_URL` num arquivo `.env` — veja `.env.example`).

---

## Variáveis de ambiente

### Backend

`terapiaAPI/.env.example` lista as variáveis de produção, sem valores — é uma
lista de conferência para o painel do Render; a API não lê arquivo `.env`.

| Variável                   | Padrão                        | Para que serve |
| -------------------------- | ----------------------------- | -------------- |
| `DB_HOST` / `DB_PORT`      | `localhost` / `5433`          | Postgres |
| `DB_NAME`                  | `terapia`                     | Banco |
| `DB_USER` / `DB_PASSWORD`  | `terapia` / `terapia_dev_only`| Credenciais |
| `SERVER_PORT`              | `PORT`, senão `8082`          | Porta da API. No Render vem de `PORT`, injetada pela plataforma |
| `JWT_SECRET`               | valor de desenvolvimento      | **Obrigatório em produção.** Assina o access token |
| `JWT_EXPIRATION_MS`        | `900000` (15 min)             | Validade do access token |
| `JWT_REFRESH_EXPIRATION_MS`| `604800000` (7 dias)          | Validade do refresh token |
| `CORS_ALLOWED_ORIGINS`     | `http://localhost:5173`       | Origens liberadas, separadas por vírgula |
| `LOGIN_MAX_TENTATIVAS`     | `5`                           | Tentativas antes do bloqueio |
| `LOGIN_MAX_TENTATIVAS_POR_CONTA` | `20`                    | Tentativas por e-mail, de qualquer origem, antes do bloqueio |
| `LOGIN_BLOQUEIO_MINUTOS`   | `15`                          | Duração do bloqueio |
| `LOGIN_PROXIES_CONFIAVEIS` | `0` (dev) / `1` (`prod`)      | Proxies à frente da API. Define de onde sai o IP do cliente no `X-Forwarded-For` |
| `ADMIN_BOOTSTRAP_EMAIL`    | vazio                         | Conta inicial (só na primeira execução) |
| `ADMIN_BOOTSTRAP_PASSWORD` | vazio                         | Senha inicial (só na primeira execução) |
| `ADMIN_BOOTSTRAP_NOME`     | `Terapeuta`                   | Nome da conta inicial |
| `IA_PROVEDOR`              | `anthropic`                   | Provedor da IA: `anthropic` ou `groq`. Cada um lê só a própria chave |
| `ANTHROPIC_API_KEY`        | vazio                         | Chave do provedor `anthropic`. Sem ela, o sistema opera em modo manual |
| `GROQ_API_KEY`             | vazio                         | Chave do provedor `groq`. **Só tem efeito com `IA_PROVEDOR=groq`** |
| `GROQ_MODEL`               | `openai/gpt-oss-120b`         | Modelo usado no Groq |
| `GROQ_BASE_URL`            | `https://api.groq.com/openai/v1` | Endpoint do Groq (útil para testes locais) |
| `IA_MODELO`                | `claude-sonnet-5`             | Modelo usado no provedor `anthropic` |
| `IA_MAX_TOKENS`            | `700`                         | Teto por resposta nas sugestões de técnicas |
| `IA_MAX_TOKENS_PLANO`      | `1600`                        | Teto na sugestão estruturada de plano, que é mais longa |
| `IA_TIMEOUT_SEGUNDOS`      | `30`                          | Timeout da chamada |
| `IA_MAX_CHAMADAS_POR_HORA` | `60`                          | Teto de chamadas por hora |
| `IA_BASE_URL`              | `https://api.anthropic.com`   | Endpoint (útil para testes locais) |
| `LOG_LEVEL`                | `INFO`                        | Nível de log da aplicação |

### Frontend

| Variável        | Padrão                  |
| --------------- | ----------------------- |
| `VITE_API_URL`  | `http://localhost:8082` |

---

## Banco de dados e migrations

As migrations ficam em `terapiaAPI/src/main/resources/db/migration` e rodam
automaticamente no boot. `spring.jpa.hibernate.ddl-auto` é `validate`: o
Hibernate nunca altera o schema, só confere se o mapeamento bate com o banco.

| Versão | O que faz |
| ------ | --------- |
| V1     | `usuarios` |
| V2     | `refresh_tokens` (guarda só o SHA-256 do token) |
| V3     | `clientes` |
| V4     | `agendamentos` |
| V5     | `prontuarios` (único por agendamento) |
| V6     | `planos_terapeuticos` |
| V7     | `pacotes` (índice único parcial: um ativo por cliente) |
| V8     | `lancamentos` (único por agendamento) |
| V9     | `concluido_em` / `cancelado_em` em agendamentos |
| V10    | `clientes.ativo` e `lancamentos.data` (competência) |
| V11    | `planos_terapeuticos.origem` (manual ou sugestão da IA revisada) |
| V12    | `usuarios.tokens_validos_apos` — faz o logout invalidar o access token |
| V13    | Índice único parcial de horário na agenda (duplo envio) |
| V14    | `clientes.versao` — controle otimista de concorrência na edição de cliente |

Regras de integridade que vivem no banco, e não só no código:

- `uq_prontuarios_agendamento` — uma sessão, um prontuário.
- `uq_lancamentos_agendamento` — uma sessão, uma cobrança.
- `uq_pacotes_cliente_ativo` — um pacote ativo por cliente.
- `uq_agendamentos_horario_ocupado` — um horário, uma sessão (canceladas de fora).
- `ck_pacotes_sessoes_realizadas` — nunca consumir mais sessões do que o contratado.
- `ck_lancamentos_pacote_por_tipo` — lançamento de pacote exige pacote; avulso não pode ter.

## Testes

### Backend

```bash
cd terapiaAPI
docker compose up -d      # o banco precisa estar no ar
./mvnw test
```

São testes de integração de verdade: sobem o contexto Spring e batem na API via
MockMvc contra Postgres real. Rodam no banco **`terapia_test`**, nunca no banco
de desenvolvimento — as suites limpam tabelas entre casos.

Cobertura por área: autenticação e bloqueio por tentativas (inclusive
`X-Forwarded-For` forjado e tentativas simultâneas), clientes (inclusive
exclusão com histórico), agenda (inclusive conflito de horário por
sobreposição), prontuário, plano terapêutico, faturamento, dashboard, fuso
horário e indisponibilidade da IA.

O resultado não pode depender do fuso da máquina. Para conferir, rode a suíte
com a JVM em outro fuso — o comportamento de negócio continua o de São Paulo:

```bash
./mvnw test -DargLine=-Duser.timezone=UTC
```

### Frontend

```bash
cd frontend
npm test          # Vitest
npm run typecheck # tsc --noEmit
npm run build     # build de produção
```

Os testes cobrem o cliente HTTP (renovação de token, tradução de erro), a
formatação de datas e valores, o fluxo de login e rota protegida, e a regra
"a IA sugere, a terapeuta decide".

---

## Arquitetura

### Backend — package by feature

Cada módulo tem entidade, repositório, service, controller e DTOs no mesmo
pacote. Não existe camada `model`/`service`/`controller` global: o que muda
junto fica junto.

Fluxo de uma requisição:

```
Controller  valida o formato (Bean Validation) e nada mais
    ↓
Service     regra de negócio, transação, orquestração
    ↓
Repository  consulta e persistência
    ↓
Postgres    constraints como rede de segurança final
```

Erros sobem como exceções de domínio (`RecursoNaoEncontradoException`,
`RegraDeNegocioException`, `OperacaoInvalidaException`,
`MuitasTentativasException`, `IaIndisponivelException`) e o
`GlobalExceptionHandler` traduz cada uma para um status HTTP e um corpo
`ErrorResponse` uniforme.

### Frontend

- `lib/api.ts` — único ponto que fala HTTP. Anexa o token, renova quando
  expira (uma renovação em voo por vez, já que o backend rotaciona o refresh)
  e transforma o erro do backend em mensagem legível.
- `lib/useRecurso.ts` — hook de carregamento com os três estados que toda tela
  precisa tratar: carregando, erro e dados. Aborta a requisição anterior
  quando as dependências mudam.
- `components/Estados.tsx` — carregando, vazio e erro com a mesma aparência em
  todas as telas.
- `styles/tokens.css` — toda cor, espaçamento, raio e tamanho de fonte. Nenhum
  componente define valor cru.

### Decisões que valem registro

**Conflito de agenda é sobreposição de intervalos, não coincidência de horário.**
Uma sessão de 1h30 às 09:00 ocupa até 10:30 e impede uma nova às 10:00. Sessões
canceladas liberam o horário; concluídas continuam ocupando. O cálculo é feito
em memória sobre as sessões do dia porque depende de `hora + duração`,
aritmética que o JPQL não expressa de forma portável — e um dia tem poucas
sessões.

**Cliente com histórico não é excluído, é inativado.** `DELETE /api/clientes/{id}`
remove de fato só quem não tem histórico; com histórico, inativa. Histórico é
qualquer agendamento (e, por ele, prontuário e lançamento), plano terapêutico
ou pacote. A resposta diz qual das duas aconteceu, para a interface dar o
retorno correto.

**"Hoje" e "agora" são de São Paulo, não do servidor.** Datas e horas do
domínio são locais (`DATE`/`TIME`/`TIMESTAMP` sem fuso): "sessão às 14h" é 14h
no fuso da terapeuta. A aplicação fixa `America/Sao_Paulo` como fuso da JVM ao
subir (`TerapiaApiApplication`), e não por variável de ambiente, para valer igual
no jar, no Docker, no `spring-boot:run` e nos testes. Sem isso, no Render (JVM
em UTC, 3h à frente) um horário daqui a 1h era recusado como "no passado" e o
dashboard virava o dia às 21h.

**O lançamento guarda a data da sessão, não a da inserção.** Um lançamento
registrado com atraso pertence ao mês do atendimento. `created_at` continua
existindo como trilha de auditoria.

**A posição da sessão no pacote é derivada, não gravada.** "3/24" é a ordem
cronológica do lançamento dentro do pacote. Derivar mantém a numeração correta
depois de excluir um lançamento do meio.

**Refresh token é opaco e revogável.** O access token é um JWT curto (15 min) e
stateless. O refresh é um UUID guardado como SHA-256 no banco: se o banco
vazar, os hashes não autenticam ninguém. Cada uso rotaciona o par e revoga o
anterior.

---

## Design System

Dois temas, uma identidade. A folha `styles/tokens.css` tem duas camadas, e a
separação entre elas é o que faz os temas funcionarem:

1. **Paleta** (`--p-*`) — as cores cruas da identidade. Nenhum componente usa
   direto; existem só para alimentar a camada 2.
2. **Tokens semânticos** — dizem o *papel* da cor (`--bg`, `--superficie`,
   `--texto`, `--acento`, `--borda`), não o tom. Trocar de tema é redefinir
   esta camada; nenhum componente precisa saber que ela mudou.

Se um arquivo de componente referenciar `--p-sage-600` direto, é bug: aquele
ponto vai ficar errado em um dos dois temas.

### Modo claro

A identidade da proposta: sage sobre cream, texto em ink, navegação escura
contra conteúdo claro. Cormorant Garamond nos títulos e números de destaque,
Inter na interface.

### Modo escuro

Não é a inversão do claro — é a mesma identidade em outro registro. O sage
continua sendo a cor do produto, só que precisa de mais luz para sobreviver ao
fundo escuro. Os fundos têm um leve viés verde em vez de cinza neutro, o que
mantém o parentesco com a paleta clara e evita aparência de terminal.

O sage luminoso (`--brilho`, `#86e0a8`) é deliberadamente restrito a
marcadores pequenos: anel de foco, indicador de navegação ativa, ponto da IA,
barra de progresso e preenchimento do botão primário. Em área grande viraria o
dashboard futurista que o produto não é.

### Como o tema é escolhido

`data-tema="claro"` ou `data-tema="escuro"` no `<html>`. Sem o atributo, vale a
preferência do sistema operacional. O seletor fica no rodapé da navegação (e
na barra superior no celular); a escolha persiste em `localStorage` e é
aplicada antes do React montar, para a primeira pintura já sair no tema certo.

### Contraste

Ambos os temas foram auditados com composição de transparência sobre todas as
telas (dashboard, agenda, clientes, ficha e suas abas, faturamento): zero
falhas WCAG AA. Ao mexer em cor, o mínimo é 4.5:1 para texto normal (inclusive
placeholder) e 3:1 para texto grande.

Contorno de campo tem token próprio, `--borda-controle`, calibrado para 3:1
contra a superfície (WCAG 1.4.11). `--borda` e `--borda-forte` só separam
superfícies e podem continuar sutis — não use nenhum dos dois em `input`,
`select` ou `textarea`.

### Toque

Com ponteiro grosso ou abaixo de 860px, todo alvo interativo (botões, abas,
escolhas, itens de menu, navegação) passa a ter 44px. No desktop com mouse a
interface continua compacta. As regras ficam no fim de `components.css` e
`layout.css`, depois das regras-base, para vencer pela ordem.

## API

Todas as rotas exigem `Authorization: Bearer <accessToken>`, exceto
`/api/health`, `/api/ping` e `/api/auth/**`.

### Autenticação

| Método | Rota                 | O que faz |
| ------ | -------------------- | --------- |
| POST   | `/api/auth/login`    | Devolve access + refresh token |
| POST   | `/api/auth/refresh`  | Rotaciona o par e revoga o anterior |
| POST   | `/api/auth/logout`   | Revoga todos os tokens da usuária |

### Clientes

| Método | Rota                             | O que faz |
| ------ | -------------------------------- | --------- |
| GET    | `/api/clientes?nome=&ativo=`     | Lista com busca e filtro de situação |
| GET    | `/api/clientes/{id}`             | Ficha |
| POST   | `/api/clientes`                  | Cadastra |
| PUT    | `/api/clientes/{id}`             | Atualiza |
| PATCH  | `/api/clientes/{id}/situacao`    | Ativa ou inativa |
| DELETE | `/api/clientes/{id}`             | Exclui sem histórico; inativa com histórico |

### Agenda

| Método | Rota                                                    | O que faz |
| ------ | ------------------------------------------------------- | --------- |
| GET    | `/api/agendamentos?data=&inicio=&fim=&status=&clienteId=` | Vista diária (`data`) ou mensal (`inicio`/`fim`) |
| GET    | `/api/agendamentos/{id}`                                | Uma sessão |
| POST   | `/api/agendamentos`                                     | Cria (recusa passado e sobreposição) |
| PUT    | `/api/agendamentos/{id}`                                | Edita (só enquanto AGENDADO) |
| PATCH  | `/api/agendamentos/{id}/status`                         | Conclui ou cancela |
| DELETE | `/api/agendamentos/{id}`                                | Exclui (só enquanto AGENDADO) |

### Prontuário

| Método | Rota                                        | O que faz |
| ------ | ------------------------------------------- | --------- |
| GET    | `/api/prontuarios/{id}`                     | Um registro |
| GET    | `/api/agendamentos/{id}/prontuario`         | Prontuário de uma sessão |
| GET    | `/api/clientes/{id}/prontuarios`            | Histórico clínico do cliente |
| POST   | `/api/prontuarios`                          | Registra (exige sessão CONCLUÍDA) |
| PUT    | `/api/prontuarios/{id}`                     | Atualiza |
| DELETE | `/api/prontuarios/{id}`                     | Remove |

### Plano terapêutico

| Método | Rota                                     | O que faz |
| ------ | ---------------------------------------- | --------- |
| GET    | `/api/clientes/{id}/planos`              | Histórico de revisões |
| GET    | `/api/clientes/{id}/planos/vigente`      | Plano atual (204 se não houver) |
| POST   | `/api/clientes/{id}/planos`              | Cria uma revisão |
| PUT    | `/api/planos/{id}`                       | Edita |
| DELETE | `/api/planos/{id}`                       | Remove |

### Faturamento

| Método | Rota                                            | O que faz |
| ------ | ----------------------------------------------- | --------- |
| GET    | `/api/faturamento/resumo?mes=AAAA-MM`           | Recebido, a receber, pacotes ativos, sessões |
| GET    | `/api/lancamentos?mes=&inicio=&fim=&status=&clienteId=` | Lista |
| POST   | `/api/lancamentos`                              | Registra a cobrança de uma sessão concluída |
| PUT    | `/api/lancamentos/{id}`                         | Corrige valor e forma |
| PATCH  | `/api/lancamentos/{id}/status`                  | Marca pago ou pendente |
| DELETE | `/api/lancamentos/{id}`                         | Remove (devolve a sessão ao pacote) |
| GET    | `/api/pacotes?ativo=`                           | Lista |
| POST   | `/api/pacotes`                                  | Cria (um ativo por cliente) |
| PUT    | `/api/pacotes/{id}`                             | Edita |
| PATCH  | `/api/pacotes/{id}/encerrar`                    | Encerra |
| DELETE | `/api/pacotes/{id}`                             | Remove (só sem sessões utilizadas) |

### Dashboard e IA

| Método | Rota                          | O que faz |
| ------ | ----------------------------- | --------- |
| GET    | `/api/dashboard`              | Hoje, próximos, semana e pendências — inclui `sessoesSemProntuario`, as 5 sessões concluídas mais antigas ainda sem registro |
| GET    | `/api/ia/status`              | Diz se a assistência está disponível |
| POST   | `/api/ia/sugestoes/tecnicas`  | Sugere técnicas e regiões |
| POST   | `/api/ia/sugestoes/plano`     | Sugere uma conduta |

---

## Segurança

**Autenticação.** Senha com BCrypt. Access token JWT HS256 de 15 minutos;
refresh token opaco de 7 dias, guardado como SHA-256 e rotacionado a cada uso.

Assinatura válida não basta. A cada requisição o filtro confirma no banco que
o subject do token corresponde a uma conta existente e que o token foi emitido
depois da última invalidação da conta. Sem a primeira checagem, um token
assinado para um e-mail que nunca existiu abriria prontuário; sem a segunda, o
logout revogaria só o refresh token e o access token continuaria valendo por
até 15 minutos. Ambas as brechas foram encontradas em auditoria e estão
cobertas por teste (`SessaoIntegrationTest`).

**Logout.** `POST /api/auth/logout` exige o access token e revoga pela
identidade autenticada: todos os refresh tokens da conta são revogados e todo
access token emitido antes do logout deixa de valer. O botão "Sair" chama a
rota autenticada — se o access token já venceu, o cliente HTTP renova uma vez e
repete — e limpa a sessão local mesmo que o servidor esteja fora do ar. Uma
auditoria encontrou o frontend chamando a rota sem o token: o servidor
respondia 401, o erro era engolido e a sessão seguia renovável. O contrato está
coberto dos dois lados (`LogoutIntegrationTest` e `App.test.tsx`).

**Enumeração de usuário.** E-mail inexistente e senha errada devolvem a mesma
mensagem e o mesmo status.

**Força bruta.** Dois tetos na mesma janela de 15 minutos, com resposta 429:

- 5 tentativas por e-mail + IP — o bloqueio fino, que não tranca a terapeuta
  quando o erro vem de outro lugar;
- 20 tentativas por e-mail, de qualquer origem — o teto que não depende de IP
  e segura quem troca de origem a cada tentativa. O custo é conhecido: estourado
  esse teto, a própria terapeuta espera a janela passar.

Cada tentativa é reservada antes de a senha ser conferida, numa operação
atômica: requisições em paralelo não passam do teto enquanto o BCrypt roda.
Falha de infraestrutura (banco fora do ar) devolve a reserva e não conta como
senha errada.

O IP vem do `X-Forwarded-For` contado **a partir do fim**
(`LOGIN_PROXIES_CONFIAVEIS`, ver `IpDoCliente`). O proxy do Render acrescenta o
IP de quem se conectou ao fim da lista e preserva o que o cliente mandou antes;
por isso o primeiro elemento — usado até a auditoria — era justamente o único
que o atacante controla, e trocá-lo a cada tentativa zerava o bloqueio. Sem
proxy declarado (desenvolvimento), o header é ignorado e vale o IP da conexão.

**Autorização.** `anyRequest().authenticated()` — toda rota fora de
`/api/health`, `/api/ping` e `/api/auth/**` exige token válido. Não há papéis porque há uma
única usuária com acesso total. Os testes de cada módulo verificam que as
rotas respondem 401 sem token.

**Dados clínicos.** Nunca viajam em query string: identificadores vão no
caminho e conteúdo vai no corpo. A listagem de clientes devolve apenas nome,
contato, modalidade e situação — queixa, condições de saúde, medicamentos e
observações só vêm no `GET /api/clientes/{id}`, quando a ficha é aberta de fato. Não aparecem em log — o binder do Hibernate
fica em `WARN` justamente para que parâmetros de query não sejam impressos por
engano em `DEBUG`. Mensagens de erro citam o recurso, nunca o texto registrado.

**Respostas de erro.** `server.error.include-message/stacktrace/binding-errors`
em `never`; erros inesperados viram `500 ERRO_INTERNO` com mensagem genérica, e
o detalhe fica no log do servidor.

**Segredos.** Nenhuma chave no código. `.env` está no `.gitignore` dos dois
projetos. `JWT_SECRET`, `ANTHROPIC_API_KEY` e `GROQ_API_KEY` vêm do ambiente; os valores padrão
do `application.yml` servem apenas para desenvolvimento local e estão marcados
como tal.

**CORS.** Lista explícita de origens via `CORS_ALLOWED_ORIGINS`.

**Usuário padrão do Spring Security.** `UserDetailsServiceAutoConfiguration`
está excluída de propósito: ela criava um usuário `user` em memória com senha
aleatória a cada boot, inútil aqui e uma conta a mais para esquecer.

**Validação de entrada.** Bean Validation em todos os DTOs, com limite de
tamanho em todo campo de texto — inclusive nos campos clínicos longos, para
conter payload abusivo sem restringir o registro real.

## Assistência por IA

A chave vive apenas no backend. O frontend nunca fala com a Anthropic: ele
chama `/api/ia/...`, e a aplicação encaminha.

O que está no lugar:

- **Opcional de verdade.** Sem `ANTHROPIC_API_KEY`, `/api/ia/status` devolve
  `disponivel: false`, a interface esconde os botões de sugestão e todo o resto
  funciona normalmente. Nenhuma operação básica depende da IA.
- **Falha não quebra nada.** Timeout, erro do provedor ou resposta em formato
  inesperado viram `503 IA_INDISPONIVEL` com uma mensagem acionável, tratada na
  tela como aviso local.
- **Custo contido.** `max_tokens` limitado, teto de chamadas por hora, e uma
  única repetição — só em falha de transporte.
- **Nada é gravado pela IA.** Os endpoints de sugestão devolvem texto e ponto.
  Gravar continua sendo um POST/PUT explícito feito pela terapeuta.
- **Origem registrada.** Quando um plano nasce de uma sugestão revisada, o
  registro guarda `origem = SUGESTAO_IA_REVISADA`. Não muda quem decidiu —
  torna verificável depois.
- **Sem vazamento em log.** Prompt e resposta nunca são registrados; falhas
  logam só a causa técnica.

O prompt de sistema instrui o modelo a não dar diagnóstico, não prescrever
medicamento e não afirmar certezas clínicas — o texto é ponto de partida para
revisão.

### Testar com uma chave real, sem versionar o segredo

A chave entra por variável de ambiente na hora de subir a API e não é escrita
em lugar nenhum. Não crie arquivo com a chave dentro do repositório — nem
`.env`, nem `application-local.yml`, nem linha comentada.

```bash
cd terapiaAPI
ANTHROPIC_API_KEY="sua-chave" ./mvnw spring-boot:run
```

Confirme que ligou, com a sessão autenticada:

```bash
curl -s http://localhost:8082/api/ia/status -H "Authorization: Bearer $TOKEN"
```

`disponivel: true` significa que a chave chegou. A partir daí os botões de
sugestão aparecem na ficha do cliente. Ao encerrar o teste, basta subir a API
sem a variável: o sistema volta ao modo manual.

Com o Groq, as duas variáveis são necessárias — só a chave não basta, porque o
provedor padrão é `anthropic`:

```bash
IA_PROVEDOR=groq GROQ_API_KEY="sua-chave" ./mvnw spring-boot:run
```

O log de inicialização diz qual provedor ficou ativo e se a credencial chegou
(nunca o valor), e avisa quando uma chave foi definida para o provedor errado.

No PowerShell, `$env:ANTHROPIC_API_KEY` persiste pelo resto da sessão do
terminal — use `$env:ANTHROPIC_API_KEY=$null` ao terminar, ou prefira um
terminal descartável. Evite passar a chave em linha de comando em máquina
compartilhada: ela fica no histórico do shell.

### Sugestão estruturada no plano terapêutico

`POST /api/ia/sugestoes/plano` devolve uma sugestão **estruturada**, não um
bloco de texto:

```json
{
  "frequencia": "1 a 2 sessoes por semana",
  "terapia": {
    "modalidade": "...", "objetivo": "...",
    "tecnicas": ["..."], "regioes": ["..."],
    "duracaoSugerida": "...", "justificativa": "...",
    "pontosDeAtencao": ["..."], "alternativas": ["..."]
  },
  "metas": ["..."]
}
```

A estrutura existe por um motivo de produto: a terapeuta precisa aproveitar
uma parte e descartar outra. Com texto corrido, a escolha seria "aceito tudo
ou reescrevo tudo". Separada em frequência, terapia e metas, cada pedaço entra
no plano por decisão dela — e as metas ainda são selecionáveis uma a uma.

A justificativa e os pontos de atenção existem para que ela entenda **por que**
a sugestão apareceu, e possa discordar com base em algo concreto.

O que a interface garante:

- nada é aplicado sozinho — enquanto ela não clicar em "Usar", o formulário
  fica como estava;
- aplicar **acrescenta** ao campo em vez de sobrescrever: um clique nunca
  apaga o que ela já escreveu;
- todos os campos continuam editáveis depois;
- o plano pode ser escrito inteiro sem tocar na IA;
- falha da IA vira aviso local, com o caminho manual intacto.

O contexto extra da avaliação (regiões, sintomas, frequência dos sintomas) é
opcional, fica recolhido por padrão e **não é gravado** — existe só para
enriquecer a sugestão. Campos em branco não viajam.

`LeitorDeSugestaoDePlano` converte a resposta do modelo. Modelo de linguagem
não é contrato: ele envolve o JSON em markdown, escreve uma frase antes, troca
lista por string, omite campo. A leitura é tolerante quanto à forma e rigorosa
quanto ao conteúdo — o que não vier utilizável não aparece, em vez de virar
campo vazio silencioso. JSON irrecuperável vira 503 com mensagem acionável.

## Deploy

Frontend no **Render** (Static Site), API no **Render** (Web Service Docker),
banco no **Neon** (PostgreSQL gerenciado) e IA pelo **Groq** — todos no plano
gratuito. Nada de deploy está automatizado
neste repositório — publicar é um passo manual. Rode as suítes (`./mvnw test`
e `npm test`) antes de publicar: o build da imagem não roda os testes, que
precisam de um Postgres real.

### Frontend — Render (Static Site)

| Configuração | Valor |
| --- | --- |
| Root Directory | `frontend` |
| Build Command | `npm ci && npm run build` |
| Publish Directory | `dist` |
| Variável | `VITE_API_URL` = URL pública da API no Render, sem barra final |
| Redirects/Rewrites | Source `/*`, Destination `/index.html`, Action **Rewrite** |

`VITE_API_URL` é embutida no build: mudou a URL da API, gere um novo build.
Ela é pública por natureza — nunca coloque segredo em variável `VITE_*`.

A regra de Rewrite é configurada no painel do Render (aba *Redirects/Rewrites*
do Static Site) e não fica versionada no repositório. Ela devolve o
`index.html` para qualquer rota, para que abrir `/clientes/...` direto ou
recarregar a página não dê 404. Arquivos que existem em `dist` (JS, CSS,
ícones) continuam sendo servidos normalmente.

### API — Render (Web Service)

Web Service com runtime **Docker**, Root Directory `terapiaAPI` (usa o
`terapiaAPI/Dockerfile`). Health Check Path: `/api/ping`.

#### Keep-alive: `/api/ping`, não `/api/health`

No plano gratuito o Render hiberna o serviço depois de um tempo sem tráfego, e
a primeira requisição seguinte espera a instância subir de novo. Para evitar
isso, um serviço externo de keep-alive chama a API a cada ~10 minutos. O alvo
desse keep-alive — e o Health Check Path do Render — é `GET /api/ping`:
público, responde `{"status":"OK"}` e não toca no banco nem na IA.

`/api/health` **não** serve para isso. Ele consulta o banco de propósito, e o
Neon gratuito só suspende o banco (scale-to-zero) depois de 5 minutos sem
conexão: um keep-alive a cada 10 minutos batendo nele manteria o banco
acordado o mês inteiro e esgotaria a cota de 100 CU-hours antes do fim do mês.
Pelo mesmo motivo, em `prod` o pool do Hikari usa `minimum-idle: 0` e
`idle-timeout` de 60s (ver `application-prod.yml`): sem uso, as conexões são
fechadas e o Neon pode dormir. O preço é a primeira requisição depois de uma
pausa esperar o banco acordar.

`/api/health` continua existindo para a verificação manual pós-deploy (ver
abaixo) e para diagnóstico.

A imagem já sobe com `SPRING_PROFILES_ACTIVE=prod` e escuta na porta que o
Render injeta em `PORT` — não é preciso definir porta. Localmente, sem `PORT`,
continua em 8082.

### Banco — Neon

Use os dados de conexão do painel do Neon nas variáveis `DB_HOST`, `DB_PORT`
(5432), `DB_NAME`, `DB_USER` e `DB_PASSWORD`. Em `prod` a URL JDBC exige TLS
(`sslmode=require`), que o Neon requer. As migrations do Flyway rodam sozinhas
na primeira subida.

### IA — Groq

| Variável | Valor |
| --- | --- |
| `IA_PROVEDOR` | `groq` |
| `GROQ_API_KEY` | segredo — só no painel do Render |
| `GROQ_MODEL` | `openai/gpt-oss-120b` (padrão; opcional) |
| `GROQ_BASE_URL` | `https://api.groq.com/openai/v1` (padrão; opcional) |

### Suba a API com o perfil de produção

```bash
SPRING_PROFILES_ACTIVE=prod
```

Isso é o que separa produção de desenvolvimento. Com o perfil `prod`,
`application-prod.yml` não dá valor padrão a nenhuma variável sensível: se
faltar qualquer uma, a aplicação **não sobe** e diz qual falta.

Existe ainda uma segunda verificação (`ValidacaoDeProducao`) que aborta o
startup se as variáveis estiverem presentes mas com os valores de
desenvolvimento — o caso de copiar o `.env` local para o servidor. Os valores
de desenvolvimento estão versionados neste repositório; com eles, qualquer
pessoa que leia o código assina um token válido e abre qualquer prontuário.

Bloqueiam o startup em `prod`:

- `JWT_SECRET` igual ao valor de desenvolvimento;
- `DB_PASSWORD` igual a `terapia_dev_only`;
- `CORS_ALLOWED_ORIGINS` vazio, com `*` ou apontando para `localhost`.

### Variáveis obrigatórias em produção

| Variável | Onde |
| --- | --- |
| `SPRING_PROFILES_ACTIVE=prod` | API — já definido na imagem Docker |
| `JWT_SECRET` | API — segredo forte, exclusivo deste ambiente, mínimo 32 caracteres |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | API — dados do Neon |
| `CORS_ALLOWED_ORIGINS` | API — domínio real do frontend no Render (`https://...onrender.com`), separado por vírgula |
| `VITE_API_URL` | Frontend — URL pública da API, definida no build |

`CORS_ALLOWED_ORIGINS` lista origens exatas, sem curinga: um domínio
personalizado ou um preview do Static Site tem outra origem e só acessa a API
se for incluído na lista.

Opcional:

| Variável | Efeito se ausente |
| --- | --- |
| `IA_PROVEDOR=groq` + `GROQ_API_KEY` (ver "IA — Groq") | A assistência por IA fica desligada; todo o resto funciona |

Gerar um `JWT_SECRET`:

```bash
openssl rand -base64 48
```

Guarde-o no gerenciador de segredos da plataforma. Ele nunca entra no Git,
no README, no `.env` versionado, nos testes ou no frontend.

### Primeira subida: criar a conta da terapeuta

`UsuarioBootstrapRunner` só age quando a tabela `usuarios` está **vazia**. Ele
não cria dados de demonstração nem múltiplas contas — só a conta inicial.

1. Defina `ADMIN_BOOTSTRAP_EMAIL` e `ADMIN_BOOTSTRAP_PASSWORD` (e, se quiser,
   `ADMIN_BOOTSTRAP_NOME`) no ambiente.
2. Suba a aplicação. O log confirma a criação da conta.
3. Entre no sistema e confirme o acesso.
4. **Remova as duas variáveis do ambiente** e reinicie.

Nunca use as credenciais de desenvolvimento (`terapeuta@teste.com` /
`senhaSegura123`) em produção. Elas existem apenas no banco local.

### O banco de produção começa limpo

Não há seed de clientes, sessões, prontuários ou lançamentos: nenhuma
migration contém dados fictícios e não existe seeder automático. O único
`ApplicationRunner` do sistema é o bootstrap acima.

Os dados de demonstração usados na validação visual existem apenas no banco
de desenvolvimento local e não acompanham o deploy.

### Verificação pós-deploy

```bash
curl https://<sua-api>/api/health
```

Deve responder `{"status":"UP", ...}`. Em seguida, faça login pela interface e
confirme que o dashboard carrega.

Confira também que o bloqueio de login enxerga o IP real: de uma rede
conhecida, erre a senha 6 vezes seguidas. A 6ª resposta deve ser 429, e o log
do Render deve mostrar `Login bloqueado temporariamente ... (origem <seu IP
público>)`. Se aparecer um IP interno ou de CDN no lugar do seu, a cadeia de
proxies não é a esperada: ajuste `LOGIN_PROXIES_CONFIAVEIS` (o teto por conta
continua protegendo enquanto isso). Espere 15 minutos, ou reinicie o serviço,
antes de entrar.

## Limitações conhecidas

- **Uma única usuária, sem modelo de posse.** Não há cadastro público, papéis
  nem multi-tenant, e nenhuma tabela tem coluna de dono. É o escopo do produto.
  A consequência precisa ser conhecida: se uma segunda conta for criada no
  banco, ela enxerga todos os dados da primeira. Servir mais de uma terapeuta
  exigiria um campo de posse em cada tabela e filtro por usuária em cada
  consulta.
- **Bloqueio de login em memória.** O contador vive no processo: reiniciar a
  aplicação zera os bloqueios, e várias instâncias não compartilham estado.
  Suficiente para uma instância e uma usuária; exigiria Redis num cenário maior.
- **O teto por conta pode ser usado para trancar a terapeuta.** Quem souber o
  e-mail consegue, errando a senha 20 vezes de origens diferentes, impedir o
  login dela por 15 minutos. É a troca consciente por não permitir tentativas
  ilimitadas contra a única conta do sistema.
- **O IP do cliente depende de a cadeia de proxies ser a declarada.** O Render
  não documenta com garantia quantos saltos acrescenta ao `X-Forwarded-For`; o
  padrão `LOGIN_PROXIES_CONFIAVEIS=1` precisa ser conferido após o deploy (ver
  "Verificação pós-deploy"). Errado, o bloqueio fino por IP perde precisão; o
  teto por conta não é afetado.
- **Teto de chamadas da IA em memória.** Mesma limitação, mesmo motivo.
- **Tokens em `localStorage`.** Não há backend de sessão por cookie. Mitigado
  pelo access token curto, pelo refresh revogável e pela invalidação de token
  no logout, mas é um compromisso consciente: XSS na aplicação alcançaria os
  tokens enquanto a sessão estiver aberta.
- **Conflito de agenda por sobreposição não é garantido no banco.** O índice
  único cobre o caso realista (duplo envio do mesmo horário). Duas requisições
  simultâneas com horários de início diferentes que se sobrepõem ainda podem
  passar as duas; fechar isso exigiria uma constraint de exclusão com
  `btree_gist`, que nem todo Postgres gerenciado permite criar.
- **Sem paginação.** As listagens devolvem tudo. Para uma agenda pessoal (dezenas
  de clientes, dezenas de sessões por mês) isso é adequado; com milhares de
  registros precisaria de paginação.
- **Testes E2E de navegador.** A validação de fluxo foi feita manualmente no
  navegador e por testes de integração de API e de componente. Não há suíte
  Playwright/Cypress.
