import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SugestaoIA } from './SugestaoIA';

/**
 * A regra central do produto: a IA sugere, a terapeuta decide.
 *
 * Estes testes existem para que ninguem, sem querer, transforme a sugestao
 * em preenchimento automatico numa refatoracao futura.
 */
describe('SugestaoIA', () => {
  const respostas = new Map<string, unknown>();

  beforeEach(() => {
    respostas.clear();
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );

    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const caminho = new URL(url, 'http://localhost').pathname;
        const corpo = respostas.get(caminho);
        if (corpo === undefined) {
          return new Response(JSON.stringify({ status: 404, error: 'X', message: 'nao mapeado' }), {
            status: 404,
            headers: { 'Content-Type': 'application/json' },
          });
        }
        return new Response(JSON.stringify(corpo), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  function montar(aoUsar = vi.fn()) {
    render(
      <SugestaoIA
        titulo="Tecnicas e regioes"
        caminho="/api/ia/sugestoes/tecnicas"
        habilitado
        montarCorpo={() => ({ queixa: 'Dores no trapezio' })}
        aoUsar={aoUsar}
      />,
    );
    return aoUsar;
  }

  it('nao aparece quando a IA esta indisponivel', async () => {
    respostas.set('/api/ia/status', { disponivel: false, motivo: 'Nao configurada' });
    montar();

    // Nada de botao de sugestao: a tela segue utilizavel em modo manual.
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /sugestao da ia/i })).not.toBeInTheDocument();
    });
  });

  it('aparece quando a IA esta disponivel', async () => {
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });
    montar();

    expect(await screen.findByRole('button', { name: /pedir sugestao da ia/i })).toBeInTheDocument();
  });

  it('mostra a sugestao como sugestao e nao escreve no campo sozinha', async () => {
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });
    respostas.set('/api/ia/sugestoes/tecnicas', {
      sugestao: 'Liberacao miofascial no trapezio superior.',
      modelo: 'claude-sonnet-5',
      geradoEm: new Date().toISOString(),
      aviso: 'Revise e edite antes de salvar: a decisao clinica e sua.',
    });

    const aoUsar = montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /pedir sugestao da ia/i }));

    expect(await screen.findByText(/liberacao miofascial no trapezio superior/i)).toBeInTheDocument();
    // O texto e identificado como sugestao e traz o aviso de revisao.
    expect(screen.getByText(/sugestao da ia · revise antes de salvar/i)).toBeInTheDocument();
    expect(screen.getByText(/a decisao clinica e sua/i)).toBeInTheDocument();
    // E nada foi aplicado ao formulario ate aqui.
    expect(aoUsar).not.toHaveBeenCalled();
  });

  it('so aplica a sugestao apos o clique explicito da terapeuta', async () => {
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });
    respostas.set('/api/ia/sugestoes/tecnicas', {
      sugestao: 'Dry Needling cervical.',
      modelo: 'claude-sonnet-5',
      geradoEm: new Date().toISOString(),
      aviso: 'Revise antes de salvar.',
    });

    const aoUsar = montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /pedir sugestao da ia/i }));
    await usuario.click(await screen.findByRole('button', { name: /usar esta sugestao/i }));

    expect(aoUsar).toHaveBeenCalledTimes(1);
    expect(aoUsar).toHaveBeenCalledWith('Dry Needling cervical.');
  });

  it('descartar remove a sugestao sem aplicar nada', async () => {
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });
    respostas.set('/api/ia/sugestoes/tecnicas', {
      sugestao: 'Ventosaterapia dorsal.',
      modelo: 'claude-sonnet-5',
      geradoEm: new Date().toISOString(),
      aviso: 'Revise antes de salvar.',
    });

    const aoUsar = montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /pedir sugestao da ia/i }));
    await usuario.click(await screen.findByRole('button', { name: /descartar/i }));

    expect(screen.queryByText(/ventosaterapia dorsal/i)).not.toBeInTheDocument();
    expect(aoUsar).not.toHaveBeenCalled();
  });

  it('falha da IA vira aviso local, nao quebra a tela', async () => {
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });
    // Sem resposta mapeada para o endpoint de sugestao: o stub devolve erro.

    const aoUsar = montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /pedir sugestao da ia/i }));

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(aoUsar).not.toHaveBeenCalled();
    // O botao continua utilizavel para uma nova tentativa.
    expect(screen.getByRole('button', { name: /pedir sugestao da ia/i })).toBeEnabled();
  });
});
