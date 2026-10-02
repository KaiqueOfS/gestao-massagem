import { useCallback, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { IconeFechar } from './Icones';

/**
 * Modal acessivel.
 *
 * - Fecha com Escape e com clique fora.
 * - Com `protegerAlteracoes`, fechar um formulario que a pessoa ja mexeu pede
 *   confirmacao antes de descartar. Vale para Escape, clique fora, o X e o
 *   "Cancelar" do rodape (que recebe `fechar` pelo render prop). Fechar por
 *   decisao do pai (depois de salvar) nunca pergunta.
 * - Prende o foco dentro do dialogo enquanto aberto (Tab e Shift+Tab).
 * - Foco inicial no primeiro campo do conteudo — nunca no botao de fechar,
 *   que obrigaria quem usa teclado a pular por ele toda vez. Sem campo, vai
 *   para o elemento marcado com data-foco-inicial (a acao segura).
 * - Devolve o foco ao elemento que abriu, ao fechar.
 * - Trava a rolagem do fundo.
 */
export function Modal({
  aberto,
  titulo,
  descricao,
  aoFechar,
  children,
  rodape,
  tamanho = 'md',
  protegerAlteracoes = false,
  aoAlterar,
  jaAlterado = false,
}: {
  aberto: boolean;
  titulo: string;
  descricao?: string;
  aoFechar: () => void;
  children: ReactNode;
  /** Pode ser uma funcao: recebe `fechar`, que respeita a protecao de alteracoes. */
  rodape?: ReactNode | ((fechar: () => void) => ReactNode);
  tamanho?: 'sm' | 'md';
  protegerAlteracoes?: boolean;
  /** Avisa o pai na primeira alteracao (para quem fecha/reabre o modal e precisa lembrar). */
  aoAlterar?: () => void;
  /** Reabre ja marcado como alterado. */
  jaAlterado?: boolean;
}) {
  const dialogoRef = useRef<HTMLDivElement>(null);
  const focoAnteriorRef = useRef<HTMLElement | null>(null);
  const idTitulo = useId();
  const idDescricao = useId();

  // Quem chama costuma passar uma funcao nova a cada render. Guardar em ref
  // impede que o efeito abaixo rode de novo — o que devolveria o foco ao
  // primeiro campo no meio da digitacao.
  const aoFecharRef = useRef(aoFechar);
  aoFecharRef.current = aoFechar;

  // Alteracoes nao salvas. Detectadas pelo que a pessoa FAZ dentro do corpo do
  // modal (digitar, escolher, clicar em botao), e nao por comparacao com um
  // valor inicial: assim cada formulario nao precisa saber se esta "sujo", e
  // um texto digitado e apagado ainda conta — o lado seguro de errar.
  const [alterado, setAlterado] = useState(false);
  const [confirmando, setConfirmando] = useState(false);
  const alteradoRef = useRef(false);
  const confirmandoRef = useRef(false);
  const focoAntesDaConfirmacaoRef = useRef<HTMLElement | null>(null);

  const aoAlterarRef = useRef(aoAlterar);
  aoAlterarRef.current = aoAlterar;

  const marcarAlterado = useCallback(() => {
    if (!protegerAlteracoes || alteradoRef.current) return;
    alteradoRef.current = true;
    setAlterado(true);
    aoAlterarRef.current?.();
  }, [protegerAlteracoes]);

  const definirConfirmando = useCallback((valor: boolean) => {
    confirmandoRef.current = valor;
    setConfirmando(valor);
  }, []);

  /** Ponto unico de "a pessoa quer sair": pergunta se ha o que perder. */
  const pedirFechamento = useCallback(() => {
    if (confirmandoRef.current) {
      // Ja perguntando: sair de novo (Escape, X) significa "continuar editando".
      continuarEditando();
      return;
    }
    if (protegerAlteracoes && alteradoRef.current) {
      focoAntesDaConfirmacaoRef.current = document.activeElement as HTMLElement | null;
      definirConfirmando(true);
      return;
    }
    aoFecharRef.current();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [protegerAlteracoes, definirConfirmando]);

  function continuarEditando() {
    definirConfirmando(false);
    // O painel de confirmacao some e o corpo reaparece: devolve o foco ao que
    // estava ativo (ou ao primeiro campo), sem perder a posicao da digitacao.
    const alvo = focoAntesDaConfirmacaoRef.current;
    requestAnimationFrame(() => {
      if (alvo && dialogoRef.current?.contains(alvo)) alvo.focus();
      else dialogoRef.current?.querySelector<HTMLElement>('.modal-body input, .modal-body textarea, .modal-body select')?.focus();
    });
  }

  function descartar() {
    definirConfirmando(false);
    alteradoRef.current = false;
    setAlterado(false);
    aoFecharRef.current();
  }

  const pedirFechamentoRef = useRef(pedirFechamento);
  pedirFechamentoRef.current = pedirFechamento;

  // Reabrir um modal comeca limpo — exceto quando o pai diz que ainda ha o que proteger.
  useEffect(() => {
    alteradoRef.current = aberto && jaAlterado;
    setAlterado(aberto && jaAlterado);
    definirConfirmando(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [aberto, definirConfirmando]);

  // Recarregar ou fechar a aba com texto digitado: o proprio navegador pergunta.
  useEffect(() => {
    if (!aberto || !protegerAlteracoes || !alterado) return;
    function aoDescarregar(evento: BeforeUnloadEvent) {
      evento.preventDefault();
      evento.returnValue = '';
    }
    window.addEventListener('beforeunload', aoDescarregar);
    return () => window.removeEventListener('beforeunload', aoDescarregar);
  }, [aberto, protegerAlteracoes, alterado]);

  // Ao abrir o painel de confirmacao, o foco vai para a acao segura.
  useEffect(() => {
    if (!confirmando) return;
    requestAnimationFrame(() =>
      dialogoRef.current?.querySelector<HTMLElement>('[data-foco-descarte]')?.focus(),
    );
  }, [confirmando]);

  useEffect(() => {
    if (!aberto) return;

    focoAnteriorRef.current = document.activeElement as HTMLElement | null;

    const overflowOriginal = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const dialogo = dialogoRef.current;
    const alvo =
      dialogo?.querySelector<HTMLElement>(
        '.modal-body input:not([type="hidden"]):not([disabled]), .modal-body textarea:not([disabled]), .modal-body select:not([disabled])',
      ) ?? dialogo?.querySelector<HTMLElement>('[data-foco-inicial]');
    (alvo ?? dialogo)?.focus();

    function aoTeclar(evento: KeyboardEvent) {
      if (evento.key === 'Escape') {
        evento.stopPropagation();
        pedirFechamentoRef.current();
        return;
      }
      if (evento.key !== 'Tab' || !dialogoRef.current) return;

      const focaveis = Array.from(
        dialogoRef.current.querySelectorAll<HTMLElement>(
          'a[href], button:not([disabled]), input:not([type="hidden"]):not([disabled]), select:not([disabled]), textarea:not([disabled]), summary, [tabindex]:not([tabindex="-1"])',
        ),
      ).filter((el) => el.offsetParent !== null);

      if (focaveis.length === 0) return;

      const primeiroEl = focaveis[0];
      const ultimoEl = focaveis[focaveis.length - 1];

      if (evento.shiftKey && document.activeElement === primeiroEl) {
        evento.preventDefault();
        ultimoEl.focus();
      } else if (!evento.shiftKey && document.activeElement === ultimoEl) {
        evento.preventDefault();
        primeiroEl.focus();
      }
    }

    document.addEventListener('keydown', aoTeclar);
    return () => {
      document.removeEventListener('keydown', aoTeclar);
      document.body.style.overflow = overflowOriginal;
      focoAnteriorRef.current?.focus();
    };
  }, [aberto]);

  if (!aberto) return null;

  return (
    <div
      className="modal-backdrop"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) pedirFechamento();
      }}
    >
      <div
        ref={dialogoRef}
        className={`modal${tamanho === 'sm' ? ' modal-sm' : ''}`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        aria-describedby={descricao ? idDescricao : undefined}
        tabIndex={-1}
      >
        <div className="modal-header">
          <div>
            <h2 id={idTitulo} className="modal-title">
              {titulo}
            </h2>
            {descricao && (
              <p id={idDescricao} className="modal-descricao">
                {descricao}
              </p>
            )}
          </div>
          <button type="button" className="btn btn-ghost btn-sm btn-icone" onClick={pedirFechamento} aria-label="Fechar">
            <IconeFechar />
          </button>
        </div>
        {/* Escondido (nao desmontado) durante a confirmacao: o texto digitado fica no formulario. */}
        <div
          className="modal-body"
          hidden={confirmando}
          // So onChange, na fase de BOLHA — nunca captura nem onInput. A captura (e o
          // onInput, que o React despacha antes de qualquer onChange) roda ANTES do
          // onChange do campo: o setState dela era descarregado antes dele, o React
          // reaplicava o valor antigo do campo controlado e o primeiro texto digitado
          // sumia (so com digitacao real; ver ModalProtecao.test.tsx). O onChange do
          // pai roda DEPOIS do do campo, no mesmo lote.
          onChange={marcarAlterado}
          onClickCapture={(e) => {
            const alvo = e.target as HTMLElement;
            const botao = alvo.closest?.('button');
            if (botao && botao.getAttribute('type') !== 'submit') marcarAlterado();
          }}
        >
          {children}
        </div>
        {rodape && (
          <div className="modal-footer" hidden={confirmando}>
            {typeof rodape === 'function' ? rodape(pedirFechamento) : rodape}
          </div>
        )}
        {confirmando && (
          <div className="modal-descarte" role="group" aria-labelledby={`${idTitulo}-descarte`}>
            <p id={`${idTitulo}-descarte`} className="modal-descarte-titulo">
              Descartar o que você escreveu?
            </p>
            <p className="modal-mensagem">
              Há alterações que ainda não foram salvas. Se você sair agora, elas serão perdidas.
            </p>
            <div className="modal-descarte-acoes">
              <button type="button" className="btn btn-secondary" onClick={continuarEditando} data-foco-descarte>
                Continuar editando
              </button>
              <button type="button" className="btn btn-danger" onClick={descartar}>
                Descartar alterações
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

/**
 * Confirmacao de acao destrutiva ou irreversivel. Nada some com um clique so.
 * O foco abre em "Voltar": Enter por reflexo nunca confirma a exclusao.
 */
export function ConfirmarAcao({
  aberto,
  titulo,
  mensagem,
  rotuloConfirmar = 'Confirmar',
  rotuloCancelar = 'Voltar',
  destrutivo = true,
  processando = false,
  aoConfirmar,
  aoCancelar,
}: {
  aberto: boolean;
  titulo: string;
  mensagem: string;
  rotuloConfirmar?: string;
  rotuloCancelar?: string;
  destrutivo?: boolean;
  processando?: boolean;
  aoConfirmar: () => void;
  aoCancelar: () => void;
}) {
  return (
    <Modal
      aberto={aberto}
      titulo={titulo}
      aoFechar={aoCancelar}
      tamanho="sm"
      rodape={
        <>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={aoCancelar}
            disabled={processando}
            data-foco-inicial
          >
            {rotuloCancelar}
          </button>
          <button
            type="button"
            className={`btn ${destrutivo ? 'btn-danger' : 'btn-primary'}`}
            onClick={aoConfirmar}
            disabled={processando}
          >
            {processando ? (
              <>
                <span className="spinner" aria-hidden="true" />
                Aguarde…
              </>
            ) : (
              rotuloConfirmar
            )}
          </button>
        </>
      }
    >
      <p className="modal-mensagem">{mensagem}</p>
    </Modal>
  );
}
