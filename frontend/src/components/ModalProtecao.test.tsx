import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { violacoesDeAcessibilidade } from '../test/axe';
import { Modal } from './Modal';

/**
 * Perda de texto clinico: antes, Escape ou um clique fora fechavam o formulario
 * e descartavam em silencio tudo o que a terapeuta tinha escrito.
 */

function Formulario({ aoFechar, protegido = true }: { aoFechar: () => void; protegido?: boolean }) {
  const [texto, setTexto] = useState('');
  return (
    <Modal
      aberto
      titulo="Registrar prontuário"
      aoFechar={aoFechar}
      protegerAlteracoes={protegido}
      rodape={(fechar) => (
        <>
          <button type="button" onClick={fechar}>
            Cancelar
          </button>
          <button type="submit" form="f">
            Salvar
          </button>
        </>
      )}
    >
      <form id="f" onSubmit={(e) => e.preventDefault()}>
        <label htmlFor="relato">Relato</label>
        <textarea id="relato" value={texto} onChange={(e) => setTexto(e.target.value)} />
      </form>
    </Modal>
  );
}

const PERGUNTA = 'Descartar o que você escreveu?';

function cliqueFora() {
  const fundo = document.querySelector('.modal-backdrop');
  if (!fundo) throw new Error('backdrop nao encontrado');
  return userEvent.setup().pointer([{ target: fundo, keys: '[MouseLeft]' }]);
}

/**
 * Regressao que so aparece digitando de verdade no navegador. O Modal marcava
 * "alterado" num handler de CAPTURA, que roda ANTES do onChange do campo. Com
 * digitacao real o setState da captura e descarregado antes do onChange, o React
 * reaplica o valor antigo do campo controlado e o PRIMEIRO texto digitado some.
 *
 * O jsdom nao reproduz o sintoma (um dispatchEvent vindo de script nao deixa os
 * microtasks rodarem entre os listeners), mas reproduz a CAUSA: a ORDEM. Este teste
 * trava a invariante — a alteracao so e registrada depois que o onChange do campo
 * ja rodou, no mesmo lote do React. O sintoma em si foi conferido no navegador real.
 */
describe('Modal: a primeira digitacao nao pode ser perdida', () => {
  it('registra a alteracao DEPOIS do onChange do campo, nunca antes', async () => {
    const ordem: string[] = [];
    function Campo() {
      const [texto, setTexto] = useState('');
      return (
        <Modal aberto titulo="Cliente" aoFechar={() => {}} protegerAlteracoes aoAlterar={() => ordem.push('modal')}>
          <label htmlFor="n">Nome</label>
          <input
            id="n"
            value={texto}
            onChange={(e) => {
              ordem.push('campo');
              setTexto(e.target.value);
            }}
          />
        </Modal>
      );
    }
    render(<Campo />);

    await userEvent.setup().type(screen.getByLabelText('Nome'), 'A');

    expect(ordem.slice(0, 2)).toEqual(['campo', 'modal']);
    expect(screen.getByLabelText('Nome')).toHaveValue('A');
  });

  it('o mesmo vale para select e textarea (change e input)', async () => {
    const ordem: string[] = [];
    function Campos() {
      const [t, setT] = useState('');
      const [o, setO] = useState('a');
      return (
        <Modal aberto titulo="Cliente" aoFechar={() => {}} protegerAlteracoes aoAlterar={() => ordem.push('modal')}>
          <label htmlFor="t">Texto</label>
          <textarea id="t" value={t} onChange={(e) => (ordem.push('texto'), setT(e.target.value))} />
          <label htmlFor="o">Opcao</label>
          <select id="o" value={o} onChange={(e) => (ordem.push('opcao'), setO(e.target.value))}>
            <option value="a">A</option>
            <option value="b">B</option>
          </select>
        </Modal>
      );
    }
    render(<Campos />);

    await userEvent.setup().selectOptions(screen.getByLabelText('Opcao'), 'b');

    expect(ordem.slice(0, 2)).toEqual(['opcao', 'modal']);
    expect(screen.getByLabelText('Opcao')).toHaveValue('b');
  });
});

describe('Modal com protegerAlteracoes', () => {
  it('sem alteracoes, Escape fecha na hora e nao pergunta nada', async () => {
    const aoFechar = vi.fn();
    render(<Formulario aoFechar={aoFechar} />);

    await userEvent.setup().keyboard('{Escape}');

    expect(aoFechar).toHaveBeenCalledTimes(1);
    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
  });

  it('com alteracoes, Escape pergunta e NAO fecha', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'Tensão cervical, melhora após a sessão');
    await user.keyboard('{Escape}');

    expect(aoFechar).not.toHaveBeenCalled();
    expect(screen.getByText(PERGUNTA)).toBeInTheDocument();
  });

  it('continuar editando mantem o texto e devolve o foco ao campo', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'texto importante');
    await user.keyboard('{Escape}');
    await user.click(screen.getByRole('button', { name: 'Continuar editando' }));

    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Relato')).toHaveValue('texto importante');
    await vi.waitFor(() => expect(screen.getByLabelText('Relato')).toHaveFocus());
  });

  it('descartar fecha de verdade', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'rascunho');
    await user.keyboard('{Escape}');
    await user.click(screen.getByRole('button', { name: 'Descartar alterações' }));

    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('Escape durante a pergunta significa continuar editando, nao fechar', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'abc');
    await user.keyboard('{Escape}');
    await user.keyboard('{Escape}');

    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Relato')).toHaveValue('abc');
  });

  it('clique fora sem alteracoes fecha', async () => {
    const aoFechar = vi.fn();
    render(<Formulario aoFechar={aoFechar} />);

    await cliqueFora();

    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('clique fora com alteracoes pergunta', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await cliqueFora();

    expect(aoFechar).not.toHaveBeenCalled();
    expect(screen.getByText(PERGUNTA)).toBeInTheDocument();
  });

  it('o botao X e o Cancelar do rodape passam pela mesma protecao', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} />);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await user.click(screen.getByRole('button', { name: 'Fechar' }));
    expect(screen.getByText(PERGUNTA)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Continuar editando' }));

    await user.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(screen.getByText(PERGUNTA)).toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
  });

  it('a pergunta recebe foco na acao segura e e anunciada como grupo rotulado', async () => {
    const user = userEvent.setup();
    render(<Formulario aoFechar={() => {}} />);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await user.keyboard('{Escape}');

    await vi.waitFor(() => expect(screen.getByRole('button', { name: 'Continuar editando' })).toHaveFocus());
    expect(screen.getByRole('group', { name: PERGUNTA })).toBeInTheDocument();
  });

  it('durante a pergunta so ela e o X ficam acessiveis: corpo e rodape saem da ordem de Tab', async () => {
    // O jsdom nao calcula layout, entao o trap de Tab em si e conferido no navegador real
    // (README, "Acessibilidade"). Aqui garantimos o que o trap pressupoe: o formulario e o
    // rodape ficam hidden (display:none), logo nao sao focaveis.
    const user = userEvent.setup();
    render(<Formulario aoFechar={() => {}} />);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await user.keyboard('{Escape}');

    expect(document.querySelector('.modal-body')).toHaveAttribute('hidden');
    expect(document.querySelector('.modal-footer')).toHaveAttribute('hidden');
    expect(screen.queryByRole('button', { name: 'Salvar' })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Relato' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Continuar editando' })).toBeVisible();
    expect(screen.getByRole('button', { name: 'Descartar alterações' })).toBeVisible();
  });

  it('o formulario escondido continua montado: o texto nao e desmontado', async () => {
    const user = userEvent.setup();
    render(<Formulario aoFechar={() => {}} />);

    await user.type(screen.getByLabelText('Relato'), 'preservado');
    await user.keyboard('{Escape}');

    const campo = document.querySelector<HTMLTextAreaElement>('#relato');
    expect(campo).not.toBeNull();
    expect(campo!.value).toBe('preservado');
  });

  it('avisa o navegador antes de recarregar a pagina com texto nao salvo', async () => {
    const user = userEvent.setup();
    render(<Formulario aoFechar={() => {}} />);

    const antes = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(antes);
    expect(antes.defaultPrevented).toBe(false);

    await user.type(screen.getByLabelText('Relato'), 'x');
    const depois = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(depois);
    expect(depois.defaultPrevented).toBe(true);
  });

  it('modal sem protegerAlteracoes continua fechando direto', async () => {
    const aoFechar = vi.fn();
    const user = userEvent.setup();
    render(<Formulario aoFechar={aoFechar} protegido={false} />);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await user.keyboard('{Escape}');

    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('fechar por decisao do pai (depois de salvar) nunca pergunta', async () => {
    function Pai() {
      const [aberto, setAberto] = useState(true);
      return (
        <>
          <button type="button" onClick={() => setAberto(false)}>
            salvou
          </button>
          <Modal aberto={aberto} titulo="Cliente" aoFechar={() => {}} protegerAlteracoes>
            <label htmlFor="n">Nome</label>
            <input id="n" />
          </Modal>
        </>
      );
    }
    const user = userEvent.setup();
    render(<Pai />);

    await user.type(screen.getByLabelText('Nome'), 'Ana');
    await user.click(screen.getByRole('button', { name: 'salvou' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
  });

  it('reabrir depois de fechar comeca limpo', async () => {
    function Pai() {
      const [aberto, setAberto] = useState(true);
      return (
        <>
          <button type="button" onClick={() => setAberto((a) => !a)}>
            alternar
          </button>
          <Modal aberto={aberto} titulo="Cliente" aoFechar={() => {}} protegerAlteracoes>
            <label htmlFor="n">Nome</label>
            <input id="n" />
          </Modal>
        </>
      );
    }
    const user = userEvent.setup();
    render(<Pai />);
    await user.type(screen.getByLabelText('Nome'), 'Ana');
    await user.click(screen.getByRole('button', { name: 'alternar' })); // fecha
    await user.click(screen.getByRole('button', { name: 'alternar' })); // reabre

    await user.keyboard('{Escape}');
    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
  });

  it('acessibilidade: o dialogo e a pergunta nao tem violacoes WCAG detectaveis', async () => {
    const user = userEvent.setup();
    const { container } = render(<Formulario aoFechar={() => {}} />);
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);

    await user.type(screen.getByLabelText('Relato'), 'x');
    await user.keyboard('{Escape}');
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);
  });
});
