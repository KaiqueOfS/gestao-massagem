# Segurança

[← Voltar ao README](../README.md)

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
mensagem e o mesmo status **e levam o mesmo tempo**: com e-mail inexistente o
login executa um BCrypt descartável. Antes só a senha errada pagava o BCrypt, e
a diferença (9 ms contra 78 ms medidos localmente) entregava quais e-mails existem.
O custo do BCrypt **não foi reduzido**.

**Erros e rastreabilidade.** Todo erro traz `requestId` (o mesmo do cabeçalho
`X-Request-Id` e das linhas de log). Mensagens de violação do banco nunca
repassam o texto do driver, que cita valores da linha.

**Redirecionamento pós-login.** O destino guardado ao redirecionar para o login
só é seguido se for caminho interno (uma única `/` inicial, sem `\`). É defesa
em profundidade: o aviso de segurança do `react-router` sobre redirecionamento
aberto não é explorável aqui (as rotas do app são fixas e nenhuma recebe URL
externa), mas o destino não depende disso.

**Dependências.** `npm audit` aponta, em dependência de runtime, o aviso do
`react-router-dom` (redirecionamento aberto via barra invertida em `<Link>`/
`navigate`); a correção está só na versão 7 (major). Não foi atualizado: o app
só navega para rotas internas fixas, não há SSR (o outro aviso do pacote é de
hidratação de SSR) e a migração 6→7 é uma mudança grande sem ganho real de
segurança aqui. O pipeline de CI bloqueia só gravidade alta/crítica em runtime.
Os avisos de `vite`, `vitest` e `esbuild` são de servidor de desenvolvimento e
não chegam ao bundle.

**Cabeçalhos do frontend.** O Static Site do Render serve os arquivos; cabeçalhos
como `Content-Security-Policy` se configuram no painel do Render (aba *Headers*),
não neste repositório. **NÃO VERIFICADO** quais estão ativos. Uma CSP é desejável
porque os tokens ficam em `localStorage` (ver "Limitações"); como as fontes agora
são do próprio domínio, a política pode ser restrita a `'self'`.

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
