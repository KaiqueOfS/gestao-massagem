import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../../components/Toast';
import type { Agendamento, Prontuario } from '../../lib/types';
import { EditorProntuario } from './EditorProntuario';

/**
 * O formulario clinico de verdade (nao um Modal de brinquedo): digitar, tentar
 * sair por todos os caminhos, voltar atras da exclusao, salvar.
 */

const SESSAO: Agendamento = {
  id: 's1',
  clienteId: 'c1',
  nomeCliente: 'Marina Albuquerque',
  data: '2026-03-09',
  hora: '09:00:00',
  duracao: 60,
  tipoTerapia: 'Massagem relaxante',
  status: 'CONCLUIDO',
  concluidoEm: null,
  canceladoEm: null,
} as unknown as Agendamento;

const EXISTENTE: Prontuario = {
  id: 'p1',
  agendamentoId: 's1',
  clienteId: 'c1',
  nomeCliente: 'Marina Albuquerque',
  dataSessao: '2026-03-09',
  horaSessao: '09:00:00',
  tipoTerapia: 'Massagem relaxante',
  queixaPaciente: 'Dor cervical',
  terapiaRealizada: 'Relaxante',
  tecnicasUtilizadas: null,
  musculosTrabalhados: null,
  materiaisUtilizados: null,
  feedbackPre: null,
  feedbackPos: null,
  relatoTerapeuta: null,
  observacoesProximaSessao: null,
  duracao: 60,
  createdAt: '2026-03-09T10:00:00',
};

const PERGUNTA = 'Descartar o que você escreveu?';

describe('EditorProntuario: protecao contra perda de texto', () => {
  let existentes: Prontuario[] = [];
  let chamadas: { metodo: string; caminho: string }[] = [];

  const responder = (corpo: unknown, status = 200) =>
    new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

  beforeEach(() => {
    existentes = [];
    chamadas = [];
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const { pathname } = new URL(url, 'http://localhost');
        chamadas.push({ metodo: init?.method ?? 'GET', caminho: pathname });
        if (init?.method === 'POST') return responder({ id: 'novo' }, 201);
        if (init?.method === 'PUT') return responder(EXISTENTE);
        if (init?.method === 'DELETE') return new Response(null, { status: 204 });
        if (pathname.endsWith('/prontuarios')) return responder(existentes);
        if (pathname === '/api/ia/status') return responder({ disponivel: false, motivo: null });
        return responder({ message: 'não mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar() {
    const aoFechar = vi.fn();
    const aoSalvar = vi.fn();
    render(
      <ProvedorDeAvisos>
        <EditorProntuario aberto sessao={SESSAO} aoFechar={aoFechar} aoSalvar={aoSalvar} />
      </ProvedorDeAvisos>,
    );
    return { aoFechar, aoSalvar };
  }

  it('sem digitar nada, Escape fecha direto', async () => {
    const { aoFechar } = montar();
    await screen.findByLabelText(/Queixas do paciente/);

    await userEvent.setup().keyboard('{Escape}');

    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('com texto digitado, Escape e clique fora perguntam e o texto sobrevive', async () => {
    const usuario = userEvent.setup();
    const { aoFechar } = montar();
    const campo = await screen.findByLabelText(/Queixas do paciente/);

    await usuario.type(campo, 'Tensao no ombro direito ha duas semanas');
    await usuario.keyboard('{Escape}');
    expect(await screen.findByText(PERGUNTA)).toBeInTheDocument();
    await usuario.click(screen.getByRole('button', { name: 'Continuar editando' }));

    const fundo = document.querySelector('.modal-backdrop')!;
    await usuario.pointer([{ target: fundo, keys: '[MouseLeft]' }]);
    expect(await screen.findByText(PERGUNTA)).toBeInTheDocument();
    await usuario.click(screen.getByRole('button', { name: 'Continuar editando' }));

    expect(aoFechar).not.toHaveBeenCalled();
    expect(screen.getByLabelText(/Queixas do paciente/)).toHaveValue('Tensao no ombro direito ha duas semanas');
  });

  it('o Cancelar do rodape tambem pergunta quando ha texto', async () => {
    const usuario = userEvent.setup();
    const { aoFechar } = montar();
    await usuario.type(await screen.findByLabelText(/Queixas do paciente/), 'algo');

    await usuario.click(screen.getByRole('button', { name: 'Cancelar' }));

    expect(await screen.findByText(PERGUNTA)).toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
  });

  it('descartar de propósito fecha', async () => {
    const usuario = userEvent.setup();
    const { aoFechar } = montar();
    await usuario.type(await screen.findByLabelText(/Queixas do paciente/), 'algo');

    await usuario.keyboard('{Escape}');
    await usuario.click(await screen.findByRole('button', { name: 'Descartar alterações' }));

    expect(aoFechar).toHaveBeenCalledTimes(1);
  });

  it('salvar fecha pelo fluxo normal, sem perguntar nada', async () => {
    const usuario = userEvent.setup();
    const { aoSalvar, aoFechar } = montar();
    await usuario.type(await screen.findByLabelText(/Queixas do paciente/), 'Dor cervical');

    await usuario.click(screen.getByRole('button', { name: 'Salvar prontuário' }));

    await waitFor(() => expect(aoSalvar).toHaveBeenCalledTimes(1));
    expect(chamadas.some((c) => c.metodo === 'POST' && c.caminho === '/api/prontuarios')).toBe(true);
    expect(screen.queryByText(PERGUNTA)).not.toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
  });

  it('desistir da exclusao nao tira a protecao do que ja foi digitado', async () => {
    existentes = [EXISTENTE];
    const usuario = userEvent.setup();
    const { aoFechar } = montar();
    const campo = await screen.findByLabelText(/Queixas do paciente/);

    await usuario.type(campo, ' e agora tambem no pescoco');
    await usuario.click(screen.getByRole('button', { name: 'Excluir' }));
    // A confirmacao de exclusao fecha o editor temporariamente; voltar atras o reabre.
    await usuario.click(await screen.findByRole('button', { name: 'Voltar' }));

    const campoDeNovo = await screen.findByLabelText(/Queixas do paciente/);
    expect(campoDeNovo).toHaveValue('Dor cervical e agora tambem no pescoco');

    await usuario.keyboard('{Escape}');
    expect(await screen.findByText(PERGUNTA)).toBeInTheDocument();
    expect(aoFechar).not.toHaveBeenCalled();
  });
});
