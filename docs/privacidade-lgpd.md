# Privacidade e proteção de dados (visão técnica)

O sistema guarda **dados pessoais e dados de saúde** (que a LGPD trata como
sensíveis): cadastro do cliente, condições de saúde, medicamentos, prontuário e
plano terapêutico. Este documento descreve **o que o software faz hoje**, o que
**ainda não faz** e o que é **decisão da terapeuta**, não de código.

> Não é parecer jurídico. São os pontos técnicos que o software precisa
> considerar; bases legais, prazos de guarda e papéis (controlador/operador)
> devem ser confirmados por quem entende da regulação aplicável à profissão.

## O que já está implementado (verificado no código)

| Tema | Como é tratado |
| --- | --- |
| **Acesso** | Todo endpoint (exceto `/api/ping`, `/api/health` e login/refresh) exige token válido; logout invalida os tokens já emitidos. |
| **Transmissão** | HTTPS no Render (HSTS no edge); conexão com o Neon exige TLS (`sslmode=require`). |
| **Logs** | Uma linha por requisição: método, **caminho sem query string**, status, duração e id. Nunca registra cabeçalhos, corpo, token, e-mail de quem está logado nem texto clínico. Coberto por teste. |
| **URL** | Dado clínico nunca viaja em query string. (O nome do cliente aparece em `?nome=` na **busca** — é dado pessoal, não clínico, e o caminho sem query é o único que vai para o log da aplicação. O log de acesso do Render/proxy pode registrar a URL completa: NÃO VERIFICADO.) |
| **Erros** | Mensagens citam o recurso, nunca o conteúdo; sem *stack trace* na resposta; a mensagem do driver do banco não é repassada nem logada (só o nome da restrição). |
| **Minimização na IA** | A requisição à IA tem só `queixa` e `terapia indicada` (ou os campos da avaliação). **Não envia** nome, ID, telefone nem e-mail do cliente. O texto livre digitado pode, porém, conter o que a terapeuta escrever — inclusive um nome. |
| **IA não grava** | Nenhum endpoint de IA persiste nada; nada enviado ou recebido é guardado ou logado. |
| **Fontes** | Autohospedadas. Antes, o Google Fonts recebia o IP de quem abria o sistema. |
| **Inativação** | Cliente com histórico não é apagado: é inativado (reversível). |

## O que ainda NÃO existe

1. **Exportação dos dados de um cliente** (acesso/portabilidade). Hoje só por
   consulta direta ao banco.
2. **Anonimização ou eliminação** de um cliente com histórico. A exclusão física
   só vale para quem nunca teve sessão, plano nem pacote.
3. **Política de retenção** aplicada pelo sistema (nada expira sozinho).
4. **Registro de consentimento** (não há campo nem tela).
5. **Trilha de auditoria** (quem leu/alterou o quê). Há uma só usuária, mas a
   exclusão física de prontuário e plano não deixa rastro.
6. **Backup configurado** (ver `docs/operacao.md`).

## Operadores externos que recebem dados

| Serviço | O que recebe | Observação |
| --- | --- | --- |
| Render | Tráfego da API e do frontend; logs de acesso | Região a confirmar |
| Neon | **Todo o banco**, inclusive dados de saúde | Região e retenção a confirmar |
| Groq (IA) | Texto livre de queixa/sintomas/observações **quando a terapeuta pede uma sugestão** | Sem chave configurada, nada é enviado. **NÃO CONFIRMADO:** se o plano usado pelo provedor retém ou usa os dados para treino — leia os termos do plano da chave em uso antes de ativar com clientes reais. |

## Por que a anonimização/exportação não foi implementada junto

Era um item da auditoria (A10). Foi **deixado como fase posterior de propósito**,
porque implementar sem decisão prévia é arriscado:

- **Prontuário tem dever de guarda.** Muitas profissões de saúde são obrigadas a
  manter o registro por um prazo; apagar ou descaracterizar um prontuário a
  pedido do cliente pode contrariar essa obrigação. Qual regra vale é decisão da
  terapeuta (e do conselho/órgão da categoria), não do software.
- **O financeiro tem retenção própria** (fiscal). Lançamentos precisam sobreviver
  a uma anonimização do cliente.
- Uma anonimização "ingênua" (trocar o nome por "Anonimizado") deixa o
  conteúdo clínico — que frequentemente identifica a pessoa — intacto, dando
  falsa sensação de conformidade.

## Proposta para a fase seguinte (quando a decisão existir)

1. **Exportação** — `GET /api/clientes/{id}/exportacao` devolvendo um JSON com
   cadastro, sessões, prontuários, planos e lançamentos do cliente. Só leitura,
   sem alterar o modelo. Baixo risco; pode vir antes de tudo.
2. **Anonimização** — `POST /api/clientes/{id}/anonimizar`, transacional, que:
   - mantém as linhas e as chaves (sessões e lançamentos continuam existindo);
   - substitui nome, contato, data de nascimento, profissão, queixa, condições de
     saúde, medicamentos e observações por valores neutros;
   - **decide** (regra a definir) o que fazer com o texto livre de prontuários e
     planos: apagar, manter ou manter apenas após o prazo de guarda;
   - fica registrada (data e quem pediu) e é **irreversível**, por isso com
     confirmação forte e backup recente.
3. **Retenção** — uma regra explícita ("prontuário: N anos após a última
   sessão") e um relatório do que venceu; nada é apagado automaticamente.
4. **Trilha de auditoria** das exclusões físicas.

## Decisões que cabem à terapeuta

- Por quanto tempo guardar prontuário e dados financeiros.
- Como tratar um pedido de eliminação de quem tem histórico clínico.
- Se e como registrar o consentimento do cliente (inclusive para o uso de IA).
- Se a IA será usada com clientes reais (depende dos termos do provedor).
