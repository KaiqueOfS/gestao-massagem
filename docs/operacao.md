# Operação

Guia para quem opera o sistema em produção (Render + Neon). Complementa a seção
"Deploy" do README. Tudo aqui está separado em **o que o projeto garante** e
**o que só se confirma nos painéis externos** — nada foi dado como verificado sem ter sido.

- [Keep-alive do Render](#keep-alive-do-render)
- [Backup e restauração do banco (Neon)](#backup-e-restauração-do-banco-neon)
- [Cenários de desastre](#cenários-de-desastre)
- [Migrations: como aplicar e como voltar atrás](#migrations-como-aplicar-e-como-voltar-atrás)
- [Observabilidade: "o sistema ficou lento, o que aconteceu?"](#observabilidade-o-sistema-ficou-lento-o-que-aconteceu)
- [Integração contínua](#integração-contínua)
- [Checklist pós-deploy](#checklist-pós-deploy)

---

## Keep-alive do Render

**Por que existe.** No plano gratuito o Render suspende o serviço depois de
15 minutos sem requisição de entrada; a próxima requisição espera a instância
subir de novo (a documentação do Render fala em cerca de 1 minuto; o cold start
medido neste projeto foi de **153 s**, porque a JVM sobe com CPU limitada).
Fontes: documentação oficial do Render ("Free web services"), consultada em 02/10/2026.

**O que resolve e o que não resolve.**

| | Mantém acordado |
| --- | --- |
| `GET /api/ping` | Render + JVM. **Não** toca o banco, então **não** impede o Neon de suspender. |
| `GET /api/health` | Render + JVM + conexão com o Neon. Mantém o banco ativo **o mês inteiro** e gasta a cota do Neon (ver README, "Keep-alive"). **Não use como keep-alive.** |

**Procedimento (feito por você, em painel externo — o projeto não cria contas nem monitores):**

1. **Antes de criar qualquer coisa, procure um monitor existente.** No monitor
   externo, busque pelo domínio da API, por `/api/ping` e por `/api/health`. Em
   02/10/2026 a instância apareceu acordada sem tráfego conhecido, o que sugere que
   já exista um. Duplicar não quebra nada, mas desperdiça checagens.
2. Se não houver: crie um monitor HTTP(S) em `GET https://<sua-api>/api/ping`,
   intervalo de **5 minutos** (o mínimo do plano gratuito do UptimeRobot; confira
   no momento). 5 min deixa 10 min de folga antes dos 15 min de suspensão — com 10
   min, uma checagem perdida já deixaria o serviço dormir.
3. Confira no Render o plano do serviço e quantos outros serviços gratuitos o
   workspace tem: as **750 horas de instância gratuitas por mês** são do workspace
   inteiro. Um serviço sempre ligado usa ~720–744 h.

**Como validar** (depois de configurar): fique 20 minutos sem usar o sistema e
chame `GET /api/ping`. Deve responder em 0,2–0,5 s, não em ~150 s.

**O que continua sem solução por código:** o Neon suspende o banco após 5 min
sem conexão e a primeira consulta depois disso espera ele acordar (~1 s medido).
É o preço de manter o banco dentro da cota gratuita (README, "Banco — Neon").

---

## Backup e restauração do banco (Neon)

> **Estado verificado:** o projeto **não configura nenhum backup próprio**. Não
> há agendamento de `pg_dump`, nem rotina de exportação, e a aplicação não tem
> botão de exportar. **NÃO VERIFICADO:** a janela de restauração e a política de
> retenção do seu plano do Neon — isso só aparece no painel do Neon. Enquanto não
> for conferido, assuma que **a única cópia dos dados é o próprio banco**.

### O que verificar no painel do Neon (uma vez)

1. Plano atual e a **janela de retenção do histórico** (restauração a um ponto
   no tempo). No plano gratuito ela é curta; anote o valor real.
2. Se a função de restauração (`Restore`) está disponível para o seu plano, e onde.
3. Região do projeto e do Render (latência).
4. Cota de computação do mês (README, "Keep-alive").

### Backup lógico (recomendado: semanal, e antes de toda migration)

Use a conexão **direta** (não a do pooler) do Neon. As variáveis abaixo são
exemplos — **os valores reais nunca entram no repositório nem neste documento**.

```bash
# DB_HOST, DB_USER, DB_NAME e PGPASSWORD vêm do painel do Neon, num terminal seu.
export PGPASSWORD='<senha-do-neon>'
pg_dump -h "$DB_HOST" -U "$DB_USER" -d "$DB_NAME" \
        --format=custom --no-owner --file="terapia-$(date +%F).dump"
```

- O arquivo contém **dados de saúde**. Guarde-o **criptografado** e fora do
  repositório (o `.gitignore` já bloqueia `*.dump`, `*.sql` e `*.bak`).
- Confira que o arquivo existe e tem tamanho plausível: `pg_restore --list arquivo.dump | head`.

### Restauração

Sempre para um **banco novo**, nunca por cima do de produção:

1. Crie um banco/branch novo no Neon (ou um Postgres local para ensaio).
2. `pg_restore --no-owner -h <host> -U <usuario> -d <banco-novo> terapia-AAAA-MM-DD.dump`
3. Aponte uma instância de teste da API (`DB_*` do banco novo) e confira: login,
   clientes, uma ficha com prontuário, o faturamento do mês.
4. Só então, se for o caso, troque `DB_HOST`/`DB_NAME`/`DB_USER`/`DB_PASSWORD` do
   serviço de produção no painel do Render (a API reinicia).
5. As migrations do Flyway já estão registradas no dump (`flyway_schema_history`),
   então a API sobe sem reaplicar nada.

**Ensaie a restauração.** Um backup que nunca foi restaurado é uma suposição. Faça
o ensaio acima (num banco descartável) ao configurar e depois a cada trimestre.

---

## Cenários de desastre

| Cenário | Efeito | O que fazer |
| --- | --- | --- |
| API fora do ar / deploy ruim | Interface mostra erro de conexão; dados intactos | Render → Deploys → *Rollback* para o deploy anterior. As migrations V15 e V16 são aditivas, então a versão anterior da API continua compatível com o banco. |
| Neon indisponível | `/api/health` devolve 503; telas autenticadas mostram "temporariamente indisponível" e **não deslogam** | Aguardar; verificar o status do Neon. Nada a fazer no código. |
| Registro apagado por engano | Sessão, prontuário ou lançamento removido | Restauração do Neon a um ponto no tempo (se a janela permitir) **ou** do último `pg_dump`, para um banco novo; copiar de volta só o que faltar. |
| Banco corrompido ou perdido | Sistema sem dados | Restaurar o último dump (acima). Sem dump e fora da janela do Neon: **os dados são irrecuperáveis** — por isso o backup lógico é recomendado. |
| Segredo vazado (`JWT_SECRET`, senha do banco, chave da IA) | Acesso indevido possível | Trocar o segredo no painel (Render/Neon/Groq). Trocar o `JWT_SECRET` invalida todas as sessões; a terapeuta entra de novo. Se foi a senha do banco, trocar no Neon **e** no Render. |
| Conta de login bloqueada (429) | Terapeuta não consegue entrar por até 15 min | Esperar a janela ou reiniciar o serviço (o contador vive em memória). |

---

## Migrations: como aplicar e como voltar atrás

As migrations rodam no boot (Flyway). O Flyway no PostgreSQL executa cada
migration **numa transação**: se uma falhar, nada dela fica aplicado e a API não
sobe, com o erro no log.

**Antes de publicar a V15** (restrição que impede sessões ativas sobrepostas),
rode a consulta abaixo no banco de produção. Ela é só leitura:

```sql
SELECT a.id AS sessao_a, b.id AS sessao_b, a.data,
       a.hora AS inicio_a, b.hora AS inicio_b
  FROM agendamentos a
  JOIN agendamentos b
    ON a.id < b.id
   AND a.status <> 'CANCELADO'
   AND b.status <> 'CANCELADO'
   AND tsrange(a.data + a.hora, a.data + a.hora + a.duracao * INTERVAL '1 minute', '[)')
    && tsrange(b.data + b.hora, b.data + b.hora + b.duracao * INTERVAL '1 minute', '[)');
```

- **Nenhuma linha:** pode publicar. A consulta tem a mesma semântica da restrição (inclusive sessões
  que atravessam a meia-noite, que a aplicação nunca criou mas um ajuste manual poderia ter criado);
  foi testada contra pares que se sobrepõem, que apenas se encostam e que estão cancelados.
- **Há linhas:** são sessões ativas que já se sobrepunham (só acontecia por
  corrida). Se pelo menos uma estiver **agendada**, corrija pela interface (edite ou cancele) e rode de novo.
  **Se as duas estiverem concluídas, a interface não permite alterar nenhuma** (concluída é irreversível por
  desenho): é preciso um ajuste direto no banco, **com backup recente e decisão da terapeuta** sobre qual
  registro está certo (por exemplo corrigir a duração ou o horário de uma delas). Não há SQL pronto de propósito:
  alterar histórico clínico não é automatizável.
  Publicar com linhas faz a migration falhar: o Flyway desfaz tudo (`Changes successfully rolled back`),
  a nova versão da API **não sobe** e o banco continua intacto, na V14 — a versão anterior da API
  segue funcionando sobre ele (testado). O Render só troca de instância depois de a nova ficar saudável?
  **NÃO VERIFICADO**: confirme no painel como o seu plano trata um deploy que não sobe.

**Voltar atrás:** as migrations não têm "down". V15 e V16 são aditivas (uma
restrição e uma coluna opcional); a versão anterior da API continua funcionando
com elas. Se precisar remover à mão, só com autorização e backup recente:
`ALTER TABLE agendamentos DROP CONSTRAINT ex_agendamentos_sem_sobreposicao;` e
`ALTER TABLE lancamentos DROP COLUMN pago_em;` (a V16 também cria
`ck_lancamentos_pago_em`, que cai junto com a coluna).

---

## Observabilidade: "o sistema ficou lento, o que aconteceu?"

Cada requisição recebe um identificador (`X-Request-Id`), devolvido no cabeçalho,
no corpo de todo erro (`requestId`) e escrito em toda linha de log da requisição.
Quando o servidor responde 5xx, a tela mostra o código: *"… (código a1b2c3d4e5f6)"*.

Cada requisição gera **uma linha** no log do Render:

```
 INFO [a1b2c3d4e5f6] GET /api/dashboard -> 200 em 183 ms
 WARN [9f8e7d6c5b4a] GET /api/clientes/… -> 200 em 2310 ms (lenta)
 WARN [77aa88bb99cc] POST /api/agendamentos -> 500 em 41 ms
```

- **WARN** marca 5xx e requisições acima de 1 s. `GET /api/ping` com sucesso não
  é registrado (o keep-alive chama a cada poucos minutos); se falhar, aparece.
- Se o identificador veio do cabeçalho `rndr-id` do Render, dá para cruzar com o
  painel do Render.
- **Nunca** vão para o log: query string (a busca de clientes manda nome em
  `?nome=`), cabeçalhos (`Authorization`), corpo de requisição ou resposta (dado
  clínico) e o e-mail de quem está logado. Há teste automatizado para isso.

**Roteiro quando alguém reclama de lentidão:**

1. Peça o horário aproximado (e o código, se houve erro).
2. No log do Render, busque o código ou o trecho de caminho (`/api/dashboard`).
3. Leia a duração. Lenta no servidor? Ou normal (< 500 ms) — então o tempo está
   na rede/Render (cold start) ou no navegador.
4. Pico logo após inatividade → cold start do Render ou do Neon (ver "Keep-alive").

**O que o projeto não tem (e não precisa, para uma usuária):** métricas de CPU e
memória, tracing distribuído e alertas. O painel do Render mostra CPU, memória e
reinícios do serviço. Se um dia houver mais de uma usuária, o próximo passo é
métricas (Micrometer) — não antes.

---

## Integração contínua

`.github/workflows/ci.yml` roda a cada push na `main` e em todo pull request:

| Job | O que roda |
| --- | --- |
| Backend | Postgres 16 (service container) → cria `terapia_test` → `./mvnw -B verify` (testes + empacotamento) |
| Frontend | `npm ci` → `npm run typecheck` → `npm test` → `npm run build` → `npm audit --omit=dev --audit-level=high` |

- O pipeline **não publica nada**. O deploy no Render continua manual.
- Falhou? Não publique. O relatório do surefire é anexado à rodada quando o backend falha.
- Não há lint no projeto, então o pipeline não roda lint (não foi criado um só para ter o passo).
- A auditoria de dependências olha só o que vai para o navegador e só gravidade
  alta ou crítica. Vulnerabilidades de ferramentas de desenvolvimento
  (vite, vitest, esbuild) não chegam ao bundle e não quebram o pipeline.

---

## Checklist pós-deploy

1. `curl https://<api>/api/ping` → `{"status":"OK"}`.
2. `curl https://<api>/api/health` → `"status":"UP"`, `"banco":"UP"`.
3. Login pela interface; o dashboard carrega.
4. Cabeçalho `X-Request-Id` presente nas respostas; `Access-Control-Max-Age: 3600`
   na resposta do preflight (`OPTIONS`) a partir do domínio do frontend.
5. Origem não autorizada bloqueada: `OPTIONS` com `Origin` diferente responde 403 sem `Access-Control-Allow-Origin`.
6. Agenda → criar uma sessão de teste → concluir (a confirmação aparece) → excluir/cancelar o que for de teste.
7. Log do Render com linhas `[<id>] GET … -> 200 em N ms`.
