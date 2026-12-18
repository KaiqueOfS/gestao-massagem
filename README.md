# Gestão Massagem

> O produto se chamava **Terapia**. O nome antigo continua, de propósito, em
> lugares internos que não aparecem para a usuária e que não se renomeiam sem
> custo: pacotes Java (`com.terapia.api`), nome do banco, nomes de projeto e as
> chaves `terapia.*` do `localStorage` (mudá-las deslogaria quem já está usando).

Sistema de gestão para terapeuta autônoma: agenda, clientes, prontuário, plano
terapêutico e faturamento — com assistência opcional de IA no registro clínico.

## Telas

Capturas de um ambiente local, com dados inventados.

![Agenda: calendário do mês e sessões do dia](docs/screenshots/agenda.png)

![Prontuário da sessão, com a anotação da sessão anterior](docs/screenshots/prontuario.png)

![Plano terapêutico vigente da cliente](docs/screenshots/plano.png)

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
- [Arquitetura](docs/arquitetura.md)
- [Design System](docs/design-system.md)
- [API](docs/api.md)
- [Segurança](docs/seguranca.md)
- [Assistência por IA](docs/ia.md)
- [Deploy](docs/deploy.md)
- [Demonstração pública (perfil demo)](docs/demo.md)
- [Operação, backup e observabilidade](docs/operacao.md)
- [Privacidade e LGPD (visão técnica)](docs/privacidade-lgpd.md)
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
| `DB_SSLMODE`               | `require` (perfil `prod`)     | Modo SSL do JDBC. Só existe para testar localmente contra um Postgres sem TLS — **em produção, não defina** |
| `DB_CONNECTION_TIMEOUT_MS` | `5000`                        | Quanto o pool espera por uma conexão antes de falhar |
| `CORS_ALLOWED_ORIGINS`     | `http://localhost:5173`       | Origens liberadas, separadas por vírgula. A resposta ao preflight traz `Access-Control-Max-Age: 3600` e expõe o cabeçalho `X-Request-Id` |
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
| V15    | Restrição de exclusão: duas sessões ativas não podem ocupar o mesmo intervalo (ver abaixo) |
| V16    | `lancamentos.pago_em` — quando foi marcado como pago (informativo; não muda nenhum total) |

Regras de integridade que vivem no banco, e não só no código:

- `uq_prontuarios_agendamento` — uma sessão, um prontuário.
- `uq_lancamentos_agendamento` — uma sessão, uma cobrança.
- `uq_pacotes_cliente_ativo` — um pacote ativo por cliente.
- `uq_agendamentos_horario_ocupado` — um horário, uma sessão (canceladas de fora).
- `ex_agendamentos_sem_sobreposicao` — sessões ativas nunca se sobrepõem, mesmo
  com horários de início diferentes (09:00–10:00 e 09:30–10:30). Restrição de
  exclusão sobre `tsrange`; **não precisa de `btree_gist`**, então funciona no
  Postgres gerenciado do Neon. Antes de aplicar em um banco com dados, rode a
  consulta de verificação de [`docs/operacao.md`](docs/operacao.md#migrations-como-aplicar-e-como-voltar-atrás).
- `ck_lancamentos_pago_em` — só lançamento pago tem data de pagamento.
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
exclusão com histórico), agenda (conflito de horário por sobreposição e
**concorrência real**: requisições disparadas ao mesmo tempo por threads
liberadas por uma barreira, para sobreposição parcial, mesmo horário e lançamento
duplicado), regra de sessão retroativa e de conclusão, prontuário, plano
terapêutico, faturamento (inclusive a regra de competência), dashboard, fuso
horário, observabilidade (identificador de requisição e o que **não** pode ir
para o log), validações e a montagem do prompt da IA.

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

Os testes cobrem o cliente HTTP (renovação de token, tradução de erro, código da
requisição), a formatação de datas e valores, o fluxo de login e rota protegida,
a regra "a IA sugere, a terapeuta decide", o fluxo **Agenda → Concluir →
Prontuário**, a proteção contra perda de texto nos modais (inclusive no
formulário clínico real), as validações de formulário e **acessibilidade
automatizada com axe-core** (WCAG 2.x A/AA) nas telas principais.

O axe roda no jsdom, que não calcula layout: a regra de **contraste de cor** e o
**trap de Tab** dos modais não podem ser verificados ali e ficam para a
conferência no navegador real (ver "Design System → Contraste").

### Integração contínua

`.github/workflows/ci.yml` roda os dois conjuntos de testes, o TypeScript e os
dois builds a cada push na `main` e em pull requests, com Postgres de verdade
para o backend. Não publica nada. Detalhes em [`docs/operacao.md`](docs/operacao.md#integração-contínua).

---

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
- **Sem paginação, por escolha.** As listagens devolvem tudo. É o produto certo
  para uma terapeuta: dezenas a poucas centenas de clientes e algumas dezenas de
  sessões por mês, e a busca de clientes já filtra no servidor. Paginar agora
  seria complexidade sem benefício medido. **Ponto de evolução:** a primeira
  listagem a paginar seria `/api/agendamentos` sem filtros e `/api/clientes`; o
  sinal para fazê-lo é a lista de clientes passar de ~500 itens ou uma resposta
  passar de ~1 s (o log mostra a duração — ver `docs/operacao.md`).
- **Preflight de CORS por URL.** Com frontend e API em domínios diferentes, o
  navegador faz um `OPTIONS` antes de cada requisição autenticada, e o cache do
  preflight (`Access-Control-Max-Age`) vale **por URL**: cada ficha de cliente, por ter
  URLs próprias, paga o preflight na primeira visita. A única forma de eliminá-los
  de vez é servir frontend e API na mesma origem (um *rewrite* `/api/*` no Static
  Site do Render). É mudança de infraestrutura e de `VITE_API_URL`/CORS, por isso
  **não foi feita**; o ganho esperado na primeira visita é de uma ida e volta
  (~0,2–0,5 s por requisição, medido). Documentado como opção, não como pendência.
- **Privacidade: faltam exportação, anonimização, retenção e consentimento.**
  Ver [`docs/privacidade-lgpd.md`](docs/privacidade-lgpd.md), que explica por que
  foram deixados para uma fase própria e o que depende da terapeuta decidir.
- **Sem lint.** O projeto não tem ESLint/Prettier configurados; o CI roda
  TypeScript estrito, testes e build. Introduzir lint seria uma decisão de estilo
  a tomar, não um conserto.
- **Teste de contraste e trap de Tab dependem do navegador.** O axe automatizado roda
  no jsdom (sem layout). Ambos foram conferidos no navegador real na auditoria.
- **Testes E2E de navegador.** A validação de fluxo foi feita manualmente no
  navegador e por testes de integração de API e de componente. Não há suíte
  Playwright/Cypress.
