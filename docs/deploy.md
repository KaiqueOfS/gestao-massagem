# Deploy

[← Voltar ao README](../README.md)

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
isso, um serviço externo de keep-alive chama a API a cada **5 minutos** (o mínimo do plano gratuito do UptimeRobot; 10 também evita o sono, mas uma checagem perdida deixa 20 min sem tráfego). **Procure um monitor existente antes de criar outro** — o procedimento completo, o que foi e o que não foi verificado estão em [`docs/operacao.md`](operacao.md#keep-alive-do-render). O alvo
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
