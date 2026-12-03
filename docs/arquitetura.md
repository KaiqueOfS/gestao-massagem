# Arquitetura

[← Voltar ao README](../README.md)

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

**A agenda é protegida no banco, não só no Java.** A checagem de sobreposição
em memória decide a mensagem; quem garante é a restrição `ex_agendamentos_sem_sobreposicao`
(V15). Duas requisições simultâneas liam o mesmo estado e passavam as duas; o
Postgres barrava a segunda com um *deadlock*, e o perdedor virava erro 500. Por
isso as escritas da agenda são serializadas por um *advisory lock* de transação
(`AgendamentoRepository.travarAgenda`): a segunda requisição espera, enxerga a
sessão da primeira e recebe o 409 normal. Custo irrelevante — há uma terapeuta e
escrita na agenda é rara. Falha de lock ou deadlock que ainda escape vira 409
(nunca 500), e cada restrição conhecida tem mensagem própria.

**Sessão retroativa é permitida.** O prontuário é o registro clínico do que
aconteceu e precisa da data real. Recusar o passado forçava a terapeuta a
agendar para o futuro só para poder "concluir", e o prontuário nascia com a
data errada. A proteção contra ano digitado errado é um intervalo de sanidade
(de 2000 até 5 anos à frente), não o relógio. Na tela, uma data passada avisa
que o registro será retroativo. Sobreposição continua valendo no passado.

**Concluir é afirmar que a sessão aconteceu.** Só é possível depois do horário
de início (relógio de São Paulo) — antes disso a tela não oferece o botão e diz
quando ele passa a existir. É irreversível (a sessão não volta para "Agendada"
nem pode ser excluída), por isso pede confirmação que explica a consequência.
As duas decisões andam juntas: sem a primeira, o caminho do dia a dia seria
agendar e concluir no futuro; sem a segunda, um clique errado seria permanente.

**Competência: o valor pertence ao mês da sessão, não ao do pagamento.**
"Recebido" e "A receber" somam por `lancamentos.data` (a data do atendimento).
Uma sessão de outubro paga em dezembro continua em outubro — como já descrevia
"O lançamento guarda a data da sessão". A alternativa (regime de caixa, por data
de pagamento) é legítima, mas mudaria o significado de números que a terapeuta
já lê; exigiria também decidir o que fazer com lançamentos antigos, de data de
pagamento desconhecida. Por isso a regra foi **mantida, documentada, dita na
tela e coberta por teste** (`pagamentoAtrasadoContaNoMesDaSessao...`). O
`pago_em` (V16) só registra *quando foi marcado como pago*, sem entrar em total
algum; lançamentos pagos antes da V16 ficam com `pago_em` vazio — a data não é
inventada. Se um dia o caixa for desejado, é uma decisão de produto que usa essa coluna.

**Perda de texto nos modais.** Esc, clique fora, o "X" e o "Cancelar" de um
formulário em que a pessoa já mexeu pedem confirmação ("Descartar o que você
escreveu?"); o formulário fica montado, só escondido, então "Continuar editando"
devolve tudo. Recarregar a página com texto não salvo aciona o aviso do navegador.
**Não há rascunho em `localStorage`/`sessionStorage` de propósito:** guardar
texto clínico no navegador seria pior para a privacidade do que o risco que ele
resolveria. O caso "sessão expirou durante a edição" é improvável (o access token
renova sozinho por até 7 dias; só expira se o refresh for revogado, por exemplo
por um logout em outra aba) e continua exigindo entrar de novo.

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
