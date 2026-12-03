# Design System

[← Voltar ao README](../README.md)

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
