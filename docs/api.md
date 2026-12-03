# API

[← Voltar ao README](../README.md)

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
| POST   | `/api/agendamentos`                                     | Cria (aceita data passada como registro retroativo; recusa sobreposição) |
| PUT    | `/api/agendamentos/{id}`                                | Edita (só enquanto AGENDADO) |
| PATCH  | `/api/agendamentos/{id}/status`                         | Conclui (só depois do horário de início) ou cancela |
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
| PATCH  | `/api/lancamentos/{id}/status`                  | Marca pago ou pendente (registra `pagoEm`) |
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
