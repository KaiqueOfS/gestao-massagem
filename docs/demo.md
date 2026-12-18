# Demonstração pública (perfil `demo`)

Uma versão do sistema para mostrar a quem não pode ter acesso aos dados reais. Roda
com **H2 em memória** e uma conta com **dados 100% fictícios**: nomes inventados,
e-mails em `example.com`, telefones `90000-xxxx`. Nada é persistido; ao reiniciar, tudo
volta ao estado inicial.

Não é o ambiente de produção e **nunca deve apontar para dados reais**. A produção segue
no perfil `prod`, com Postgres (ver [Deploy](deploy.md)).

## Como subir

### Docker (front e API juntos)

O `Dockerfile.demo`, na raiz, builda o frontend, coloca-o dentro do jar e sobe tudo num
único container, no mesmo endereço (sem CORS entre as duas partes). O contexto do build é
a raiz do repositório:

```powershell
docker build -f Dockerfile.demo -t gestao-massagem-demo .
docker run --rm -p 8082:8082 `
  -e JWT_SECRET="<segredo com 32+ caracteres>" `
  -e DEMO_PASSWORD="<senha da conta demo>" `
  gestao-massagem-demo
```

Abra `http://localhost:8082` e entre com `demo@example.com` e a senha de `DEMO_PASSWORD`.

### Sem Docker

Em dois terminais, a API com o perfil `demo` e o frontend em modo de desenvolvimento:

```powershell
cd terapiaAPI
$env:SPRING_PROFILES_ACTIVE = "demo"
$env:JWT_SECRET = "<segredo com 32+ caracteres>"
$env:DEMO_PASSWORD = "<senha da conta demo>"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173"
./mvnw spring-boot:run
```

```powershell
cd frontend
npm run dev
```

## Variáveis de ambiente

Os dois segredos **não têm valor padrão**. Sem eles a aplicação recusa subir e diz qual
falta; nada fica no código nem na imagem.

| Variável | Obrigatória | O que é |
|---|---|---|
| `JWT_SECRET` | sim | Assina os tokens. Mínimo de 32 caracteres; o valor de desenvolvimento do `application.yml` é recusado. Gere com `openssl rand -base64 48`. |
| `DEMO_PASSWORD` | sim | Senha da conta demo. Mínimo de 8 caracteres. |
| `DEMO_EMAIL` | não | E-mail da conta demo. Padrão: `demo@example.com`. |
| `DEMO_NOME` | não | Nome exibido da conta demo. |
| `CORS_ALLOWED_ORIGINS` | não | Origens permitidas, separadas por vírgula. Defina com o endereço público da demo quando houver proxy HTTPS na frente; com o front servido pelo próprio jar e sem proxy, não é preciso. |
| `LOGIN_PROXIES_CONFIAVEIS` | não | Quantos proxies ficam à frente da API. Padrão `1` na demo (ver [Segurança](seguranca.md)); use `0` se a API for acessada direto. |
| `SERVER_PORT` / `PORT` | não | Porta. Padrão `8082`. |

## O que o perfil muda

- **Banco:** H2 em memória (`jdbc:h2:mem:`). O schema vem das entidades (`ddl-auto=create`) e
  o Flyway fica desligado, porque as migrations usam recursos exclusivos do Postgres
  (`gen_random_uuid()`, índice único parcial, `EXCLUDE USING gist`).
- **Conta e dados:** o `DemoSeeder` cria a conta demo e uma agenda de exemplo (8 clientes,
  sessões passadas e futuras com datas relativas a hoje, prontuários, planos, pacotes e
  lançamentos). Usa os mesmos *services* da API, então as regras de negócio valem também
  para os dados de exemplo.
- **Conta compartilhada:** não existe cadastro de novas contas nem troca de nome ou senha;
  a API não tem essas rotas, e o `UsuarioBootstrapRunner` (que criaria uma conta pelas
  variáveis `ADMIN_BOOTSTRAP_*`) não é carregado no perfil `demo`. Um teste
  (`PerfilDemoIntegrationTest`) falha se alguém criar uma rota de conta sem bloqueá-la.
- **IA desligada:** a demo não chama serviço externo, mesmo que haja chave no ambiente.
  Qualquer visitante gastaria a cota.
- **Frontend no jar:** uma segunda cadeia de segurança, só no perfil `demo`, libera a leitura
  (`GET`/`HEAD`) do que não está sob `/api`. Tudo sob `/api` continua exigindo token.

## Travas de segurança

O perfil recusa subir (antes de criar qualquer conexão com banco) se:

- a URL do banco não for `jdbc:h2:mem:...`. Com `ddl-auto=create`, apontar a demo para um
  banco real **apagaria as tabelas**, e uma `SPRING_DATASOURCE_URL` esquecida no ambiente
  venceria o arquivo de configuração;
- `JWT_SECRET` for o valor de desenvolvimento, vazio ou curto;
- `DEMO_PASSWORD` estiver ausente ou tiver menos de 8 caracteres.

## Limites conhecidos

- **Sem proteção contra escritas simultâneas na agenda.** No Postgres, o lock consultivo e a
  restrição de exclusão da V15 fecham a corrida entre duas sessões no mesmo horário. No H2
  o lock é um substituto que não trava nada e a restrição não existe. A checagem de
  conflito do `AgendamentoService` continua valendo; só a corrida exata entre dois pedidos
  simultâneos fica sem rede de segurança.
- **O H2 não reproduz o banco de produção.** O comportamento coberto pelo Postgres (índices
  parciais, restrições `CHECK`) não é exercitado aqui. Os testes de integração do restante
  do sistema continuam rodando contra Postgres.
- **A conta é uma só para todos os visitantes.** "Sair" revoga os tokens da conta inteira
  (ver `AuthService.logout`) e derruba a sessão dos outros visitantes. Além disso, o limite
  de tentativas de login por conta (`LOGIN_MAX_TENTATIVAS_POR_CONTA`) pode ser esgotado por
  qualquer pessoa, bloqueando a demo por `LOGIN_BLOQUEIO_MINUTOS`.
- **Visitantes podem alterar e apagar os dados de exemplo.** Eles voltam ao normal na próxima
  reinicialização.
- **A senha da demo não é exibida na tela de login.** Quem for mostrar a demo precisa
  informá-la por outro caminho.
