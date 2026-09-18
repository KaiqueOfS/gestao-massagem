import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SugestaoDePlano } from './SugestaoDePlano';

/**
 * A regra do produto no plano terapeutico: a IA sugere, a profissional
 * decide. Estes casos existem para que uma refatoracao futura nao transforme
 * a sugestao em preenchimento automatico.
 */
describe('SugestaoDePlano', () => {
  const respostas = new Map<string, unknown>();
  let corposEnviados: unknown[] = [];

  const SUGESTAO = {
    frequencia: '1 a 2 sessoes por semana',
    terapia: {
      modalidade: 'Liberacao miofascial',
      objetivo: 'Reduzir tensao cervical',
      tecnicas: ['Liberacao miofascial', 'Dry Needling'],
      regioes: ['Trapezio', 'Cervical'],
      duracaoSugerida: 'Reavaliar apos 4 sessoes',
      justificativa: 'Dor 7 de 10 com tensao cervical relatada',
      pontosDeAtencao: ['Confirmar ausencia de contraindicacao'],
      alternativas: ['Termoterapia'],
    },
    metas: ['Reduzir a dor para 3 de 10', 'Recuperar rotacao cervical', 'Melhorar o sono'],
    modelo: 'claude-sonnet-5',
    geradoEm: new Date().toISOString(),
    aviso: 'Sugestao gerada por IA. Revise, edite e decida antes de aplicar.',
  };

  beforeEach(() => {
    respostas.clear();
    corposEnviados = [];
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    respostas.set('/api/ia/status', { disponivel: true, motivo: null });

    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const caminho = new URL(url, 'http://localhost').pathname;
        if (init?.body) corposEnviados.push(JSON.parse(init.body as string));
        const corpo = respostas.get(caminho);
        if (corpo === undefined) {
          return new Response(JSON.stringify({ error: 'IA_INDISPONIVEL', message: 'IA fora do ar.' }), {
            status: 503,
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

  function montar() {
    const aoUsarFrequencia = vi.fn();
    const aoUsarTerapia = vi.fn();
    const aoUsarMetas = vi.fn();
    render(
      <SugestaoDePlano
        habilitado
        montarCorpo={() => ({ queixaPrincipal: 'Dor cervical', nivelDor: 7 })}
        aoUsarFrequencia={aoUsarFrequencia}
        aoUsarTerapia={aoUsarTerapia}
        aoUsarMetas={aoUsarMetas}
      />,
    );
    return { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas };
  }

  async function gerar(usuario: ReturnType<typeof userEvent.setup>) {
    await usuario.click(await screen.findByRole('button', { name: /gerar sugestao/i }));
    await screen.findByText(/revise antes de aplicar/i);
  }

  it('some quando a IA nao esta configurada', async () => {
    respostas.set('/api/ia/status', { disponivel: false, motivo: 'Nao configurada' });
    montar();

    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /gerar sugestao/i })).not.toBeInTheDocument();
    });
  });

  it('mostra a sugestao estruturada nas tres areas', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    expect(screen.getByText('Frequencia')).toBeInTheDocument();
    expect(screen.getByText('1 a 2 sessoes por semana')).toBeInTheDocument();
    expect(screen.getByText('Terapia indicada')).toBeInTheDocument();
    // A modalidade aparece em destaque e tambem como etiqueta de tecnica.
    expect(screen.getAllByText('Liberacao miofascial').length).toBeGreaterThan(0);
    expect(screen.getByText(/Reduzir tensao cervical/)).toBeInTheDocument();
    expect(screen.getByText(/Dor 7 de 10/)).toBeInTheDocument();
    expect(screen.getByText('Metas propostas')).toBeInTheDocument();
    expect(screen.getByText(/Reduzir a dor para 3 de 10/)).toBeInTheDocument();
  });

  it('nao aplica nada sozinha ao gerar', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    expect(aoUsarFrequencia).not.toHaveBeenCalled();
    expect(aoUsarTerapia).not.toHaveBeenCalled();
    expect(aoUsarMetas).not.toHaveBeenCalled();
  });

  it('cada area e aplicada em separado, so no clique', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    const botoes = screen.getAllByRole('button', { name: /^usar$/i });
    await usuario.click(botoes[0]);

    expect(aoUsarFrequencia).toHaveBeenCalledWith('1 a 2 sessoes por semana');
    // Aplicar a frequencia nao arrasta terapia nem metas junto.
    expect(aoUsarTerapia).not.toHaveBeenCalled();
    expect(aoUsarMetas).not.toHaveBeenCalled();
  });

  it('a conduta aplicada carrega objetivo, tecnicas, regioes e pontos de atencao', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarTerapia } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);
    const botoes = screen.getAllByRole('button', { name: /^usar$/i });
    await usuario.click(botoes[1]);

    expect(aoUsarTerapia).toHaveBeenCalledTimes(1);
    const [modalidade, conduta] = aoUsarTerapia.mock.calls[0];
    expect(modalidade).toBe('Liberacao miofascial');
    expect(conduta).toContain('Objetivo: Reduzir tensao cervical');
    expect(conduta).toContain('Dry Needling');
    expect(conduta).toContain('Trapezio');
    expect(conduta).toContain('Pontos de atencao');
  });

  it('metas desmarcadas nao sao aplicadas', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarMetas } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    // Todas vêm marcadas; a profissional desmarca a que nao serve.
    const caixas = screen.getAllByRole('checkbox');
    expect(caixas).toHaveLength(3);
    await usuario.click(caixas[2]);

    const botoes = screen.getAllByRole('button', { name: /^usar$/i });
    await usuario.click(botoes[botoes.length - 1]);

    expect(aoUsarMetas).toHaveBeenCalledWith([
      'Reduzir a dor para 3 de 10',
      'Recuperar rotacao cervical',
    ]);
  });

  it('descartar remove a sugestao sem aplicar nada', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);
    await usuario.click(screen.getByRole('button', { name: /descartar sugestao/i }));

    expect(screen.queryByText(/revise antes de aplicar/i)).not.toBeInTheDocument();
    expect(aoUsarFrequencia).not.toHaveBeenCalled();
    expect(aoUsarTerapia).not.toHaveBeenCalled();
    expect(aoUsarMetas).not.toHaveBeenCalled();
    // E volta ao convite, de onde da para gerar outra.
    expect(screen.getByRole('button', { name: /gerar sugestao/i })).toBeInTheDocument();
  });

  it('falha da IA vira aviso e o caminho manual continua aberto', async () => {
    // Sem resposta mapeada para o endpoint: o stub devolve 503.
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /gerar sugestao/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/IA fora do ar/i);
    expect(screen.getByRole('button', { name: /gerar sugestao/i })).toBeEnabled();
  });

  it('envia apenas o contexto preenchido, nada a mais', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByText(/acrescentar contexto/i));
    await usuario.type(screen.getByLabelText(/regioes do corpo/i), 'Cervical');
    await gerar(usuario);

    const enviado = corposEnviados.at(-1) as Record<string, unknown>;
    expect(enviado.queixaPrincipal).toBe('Dor cervical');
    expect(enviado.regioesCorporais).toBe('Cervical');
    // Campos em branco nao viajam com texto vazio.
    expect(enviado.sintomas).toBeNull();
    expect(enviado.frequenciaSintomas).toBeNull();
  });

  it('exibe o aviso de que o conteudo foi gerado por IA', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    expect(screen.getByText(/Sugestao gerada por IA/i)).toBeInTheDocument();
  });
});
