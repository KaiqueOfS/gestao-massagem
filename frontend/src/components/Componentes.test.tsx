import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { MenuAcoes } from './MenuAcoes';
import { ConfirmarAcao, Modal } from './Modal';
import { ProvedorDeAvisos, useAvisos } from './Toast';

/**
 * Comportamentos de teclado e foco dos componentes base. Sao eles que
 * decidem se a terapeuta consegue usar o sistema sem mouse — e se um Enter
 * por reflexo apaga alguma coisa.
 */

describe('Modal', () => {
  it('abre com foco no primeiro campo, nao no botao de fechar', async () => {
    render(
      <Modal aberto titulo="Novo cliente" aoFechar={() => {}}>
        <label htmlFor="nome">Nome</label>
        <input id="nome" />
      </Modal>,
    );
    expect(screen.getByLabelText('Nome')).toHaveFocus();
  });

  it('Escape fecha', async () => {
    const aoFechar = vi.fn();
    render(
      <Modal aberto titulo="Teste" aoFechar={aoFechar}>
        <input aria-label="campo" />
      </Modal>,
    );
    await userEvent.setup().keyboard('{Escape}');
    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('digitar no campo nao devolve o foco ao inicio quando o pai re-renderiza', async () => {
    function Pai() {
      const [texto, setTexto] = useState('');
      // aoFechar novo a cada render: o caso comum em quem usa o Modal.
      return (
        <Modal aberto titulo="Teste" aoFechar={() => setTexto('')}>
          <input aria-label="primeiro" />
          <input aria-label="segundo" value={texto} onChange={(e) => setTexto(e.target.value)} />
        </Modal>
      );
    }
    render(<Pai />);
    const usuario = userEvent.setup();
    await usuario.click(screen.getByLabelText('segundo'));
    await usuario.type(screen.getByLabelText('segundo'), 'abc');
    expect(screen.getByLabelText('segundo')).toHaveFocus();
    expect(screen.getByLabelText('segundo')).toHaveValue('abc');
  });

  it('confirmacao destrutiva abre com foco em "Voltar": Enter por reflexo nao exclui', async () => {
    const aoConfirmar = vi.fn();
    render(
      <ConfirmarAcao
        aberto
        titulo="Excluir"
        mensagem="Tem certeza?"
        rotuloConfirmar="Excluir"
        aoConfirmar={aoConfirmar}
        aoCancelar={() => {}}
      />,
    );
    expect(screen.getByRole('button', { name: 'Voltar' })).toHaveFocus();
    await userEvent.setup().keyboard('{Enter}');
    expect(aoConfirmar).not.toHaveBeenCalled();
  });
});

describe('MenuAcoes', () => {
  function montar() {
    const cancelar = vi.fn();
    const excluir = vi.fn();
    render(
      <MenuAcoes
        rotulo="Mais ações"
        acoes={[
          { rotulo: 'Cancelar sessão', aoEscolher: cancelar },
          { rotulo: 'Excluir agendamento', aoEscolher: excluir, destrutiva: true },
        ]}
      />,
    );
    return { cancelar, excluir };
  }

  it('ao abrir, o foco vai ao primeiro item; setas navegam', async () => {
    montar();
    const usuario = userEvent.setup();
    await usuario.click(screen.getByRole('button', { name: 'Mais ações' }));

    expect(screen.getByRole('menuitem', { name: 'Cancelar sessão' })).toHaveFocus();
    await usuario.keyboard('{ArrowDown}');
    expect(screen.getByRole('menuitem', { name: 'Excluir agendamento' })).toHaveFocus();
    await usuario.keyboard('{ArrowDown}');
    expect(screen.getByRole('menuitem', { name: 'Cancelar sessão' })).toHaveFocus();
  });

  it('Escape fecha e devolve o foco ao botao', async () => {
    montar();
    const usuario = userEvent.setup();
    const botao = screen.getByRole('button', { name: 'Mais ações' });
    await usuario.click(botao);
    await usuario.keyboard('{Escape}');

    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(botao).toHaveFocus();
  });

  it('escolher uma acao fecha o menu e executa so ela', async () => {
    const { cancelar, excluir } = montar();
    const usuario = userEvent.setup();
    await usuario.click(screen.getByRole('button', { name: 'Mais ações' }));
    await usuario.click(screen.getByRole('menuitem', { name: 'Cancelar sessão' }));

    expect(cancelar).toHaveBeenCalledTimes(1);
    expect(excluir).not.toHaveBeenCalled();
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });
});

describe('Avisos', () => {
  function Disparador({ aoEscolher }: { aoEscolher: () => void }) {
    const avisos = useAvisos();
    return (
      <button
        type="button"
        onClick={() => avisos.sucesso('Sessão concluída.', { rotulo: 'Registrar prontuário', aoEscolher })}
      >
        concluir
      </button>
    );
  }

  it('aviso com acao oferece o proximo passo e fecha ao usar', async () => {
    const aoEscolher = vi.fn();
    render(
      <ProvedorDeAvisos>
        <Disparador aoEscolher={aoEscolher} />
      </ProvedorDeAvisos>,
    );
    const usuario = userEvent.setup();
    await usuario.click(screen.getByRole('button', { name: 'concluir' }));

    expect(screen.getByRole('status')).toHaveTextContent('Sessão concluída.');
    await usuario.click(screen.getByRole('button', { name: 'Registrar prontuário' }));

    expect(aoEscolher).toHaveBeenCalledTimes(1);
    expect(screen.queryByText('Sessão concluída.')).not.toBeInTheDocument();
  });

  it('aviso com acao nao some enquanto o ponteiro esta sobre ele', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      render(
        <ProvedorDeAvisos>
          <Disparador aoEscolher={() => {}} />
        </ProvedorDeAvisos>,
      );
      const usuario = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
      await usuario.click(screen.getByRole('button', { name: 'concluir' }));
      await usuario.hover(screen.getByRole('status'));

      act(() => {
        vi.advanceTimersByTime(20_000);
      });
      expect(screen.getByText('Sessão concluída.')).toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});

describe('Avisos e navegação', () => {
  function TelaComAviso() {
    const avisos = useAvisos();
    const navegar = useNavigate();
    return (
      <>
        <button
          type="button"
          onClick={() => avisos.sucesso('Sessão concluída.', { rotulo: 'Registrar prontuário', aoEscolher: () => {} })}
        >
          concluir
        </button>
        <button type="button" onClick={() => avisos.sucesso('Cliente salvo.')}>
          salvar
        </button>
        <button type="button" onClick={() => navegar('/outra')}>
          sair
        </button>
      </>
    );
  }

  it('aviso com acao sai ao trocar de tela; aviso simples permanece', async () => {
    render(
      <MemoryRouter initialEntries={['/agenda']} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProvedorDeAvisos>
          <Routes>
            <Route path="/agenda" element={<TelaComAviso />} />
            <Route path="/outra" element={<p>outra tela</p>} />
          </Routes>
        </ProvedorDeAvisos>
      </MemoryRouter>,
    );
    const usuario = userEvent.setup();
    await usuario.click(screen.getByRole('button', { name: 'concluir' }));
    await usuario.click(screen.getByRole('button', { name: 'salvar' }));
    await usuario.click(screen.getByRole('button', { name: 'sair' }));

    expect(await screen.findByText('outra tela')).toBeInTheDocument();
    expect(screen.queryByText('Sessão concluída.')).not.toBeInTheDocument();
    expect(screen.getByText('Cliente salvo.')).toBeInTheDocument();
  });
});
