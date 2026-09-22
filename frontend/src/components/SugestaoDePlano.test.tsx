import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SugestaoDePlano, type Desfazer } from './SugestaoDePlano';

/**
 * A regra do produto no plano terapeutico: a IA sugere, a profissional
 * decide. Estes casos existem para que uma refatoracao futura nao transforme
 * a sugestao em preenchimento automatico.
 */
describe('SugestaoDePlano', () => {
  const respostas = new Map<string, unknown>();
  let corposEnviados: unknown[] = [];

  const SUGESTAO = {
    frequencia: '1 a 2 sessões por semana',
    terapia: {
      modalidade: 'Liberação miofascial',
      objetivo: 'Reduzir tensão cervical',
      tecnicas: ['Liberação miofascial', 'Dry Needling'],
      regioes: ['Trapézio', 'Cervical'],
      duracaoSugerida: 'Reavaliar após 4 sessões',
      justificativa: 'Dor 7 de 10 com tensão cervical relatada',
      pontosDeAtencao: ['Confirmar ausência de contraindicação'],
      alternativas: ['Termoterapia'],
    },
    metas: ['Reduzir a dor para 3 de 10', 'Recuperar rotação cervical', 'Melhorar o sono'],
    modelo: 'claude-sonnet-5',
    geradoEm: new Date().toISOString(),
    aviso: 'Sugestão gerada por IA a partir das informações enviadas. Revise, edite e decida antes de aplicar.',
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

  function montar({ habilitado = true, desfazerAceita = true } = {}) {
    const desfazer = vi.fn<Desfazer>(() => desfazerAceita);
    const aoUsarFrequencia = vi.fn(() => desfazer);
    const aoUsarTerapia = vi.fn(() => desfazer);
    const aoUsarMetas = vi.fn(() => desfazer);
    render(
      <SugestaoDePlano
        habilitado={habilitado}
        motivoDesabilitado="Informe a queixa principal para gerar uma sugestão."
        montarCorpo={() => ({ queixaPrincipal: 'Dor cervical', nivelDor: 7 })}
        aoUsarFrequencia={aoUsarFrequencia}
        aoUsarTerapia={aoUsarTerapia}
        aoUsarMetas={aoUsarMetas}
      />,
    );
    return { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas, desfazer };
  }

  async function gerar(usuario: ReturnType<typeof userEvent.setup>) {
    await usuario.click(await screen.findByRole('button', { name: /gerar sugestão/i }));
    await screen.findByText(/sugestão gerada por ia — revise antes de aplicar/i);
  }

  it('some quando a IA nao esta configurada', async () => {
    respostas.set('/api/ia/status', { disponivel: false, motivo: 'Não configurada' });
    montar();

    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /gerar sugestão/i })).not.toBeInTheDocument();
    });
  });

  it('sem queixa, o motivo do bloqueio fica visivel, nao so em tooltip', async () => {
    montar({ habilitado: false });

    const botao = await screen.findByRole('button', { name: /gerar sugestão/i });
    expect(botao).toBeDisabled();
    expect(screen.getByText(/informe a queixa principal/i)).toBeVisible();
    expect(botao).toHaveAccessibleDescription(/informe a queixa principal/i);
  });

  it('mostra a sugestao estruturada nas tres areas', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    expect(screen.getByRole('heading', { name: 'Frequência' })).toBeInTheDocument();
    expect(screen.getByText('1 a 2 sessões por semana')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Terapia indicada' })).toBeInTheDocument();
    // A modalidade aparece em destaque e tambem como etiqueta de tecnica.
    expect(screen.getAllByText('Liberação miofascial').length).toBeGreaterThan(0);
    expect(screen.getByText(/Reduzir tensão cervical/)).toBeInTheDocument();
    expect(screen.getByText(/Dor 7 de 10/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Objetivos do tratamento' })).toBeInTheDocument();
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
    await usuario.click(screen.getByRole('button', { name: /usar frequência/i }));

    expect(aoUsarFrequencia).toHaveBeenCalledWith('1 a 2 sessões por semana');
    // Aplicar a frequencia nao arrasta terapia nem metas junto.
    expect(aoUsarTerapia).not.toHaveBeenCalled();
    expect(aoUsarMetas).not.toHaveBeenCalled();
    expect(screen.getByText(/usado no formulário/i)).toBeInTheDocument();
  });

  it('o botao Usar nao compete com o salvar do formulario (nao e primario)', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    for (const botao of screen.getAllByRole('button', { name: /^usar /i })) {
      expect(botao).not.toHaveClass('btn-primary');
    }
  });

  it('a conduta aplicada carrega objetivo, tecnicas, regioes e pontos de atencao', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarTerapia } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);
    await usuario.click(screen.getByRole('button', { name: /usar terapia indicada/i }));

    expect(aoUsarTerapia).toHaveBeenCalledTimes(1);
    const [modalidade, conduta] = aoUsarTerapia.mock.calls[0] as unknown as [string, string];
    expect(modalidade).toBe('Liberação miofascial');
    expect(conduta).toContain('Objetivo: Reduzir tensão cervical');
    expect(conduta).toContain('Dry Needling');
    expect(conduta).toContain('Trapézio');
    expect(conduta).toContain('Pontos de atenção');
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
    await usuario.click(screen.getByRole('button', { name: /usar objetivos do tratamento/i }));

    expect(aoUsarMetas).toHaveBeenCalledWith(['Reduzir a dor para 3 de 10', 'Recuperar rotação cervical']);
  });

  it('desfazer devolve o bloco ao estado de "Usar"', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { desfazer } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);
    await usuario.click(screen.getByRole('button', { name: /usar frequência/i }));
    await usuario.click(screen.getByRole('button', { name: /desfazer/i }));

    expect(desfazer).toHaveBeenCalledTimes(1);
    expect(screen.queryByText(/usado no formulário/i)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /usar frequência/i })).toBeInTheDocument();
  });

  it('desfazer recusado (campo editado depois) explica e nao some com o estado', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar({ desfazerAceita: false });
    const usuario = userEvent.setup();

    await gerar(usuario);
    await usuario.click(screen.getByRole('button', { name: /usar frequência/i }));
    await usuario.click(screen.getByRole('button', { name: /desfazer/i }));

    expect(screen.getByText(/foi editado depois de usar a sugestão/i)).toBeInTheDocument();
    expect(screen.getByText(/usado no formulário/i)).toBeInTheDocument();
  });

  it('fechar a sugestao remove o bloco sem aplicar nada', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    const { aoUsarFrequencia, aoUsarTerapia, aoUsarMetas } = montar();
    const usuario = userEvent.setup();

    await gerar(usuario);
    await usuario.click(screen.getByRole('button', { name: /fechar sugestão/i }));

    expect(screen.queryByText(/revise antes de aplicar/i)).not.toBeInTheDocument();
    expect(aoUsarFrequencia).not.toHaveBeenCalled();
    expect(aoUsarTerapia).not.toHaveBeenCalled();
    expect(aoUsarMetas).not.toHaveBeenCalled();
    // E volta ao convite, de onde da para gerar outra.
    expect(screen.getByRole('button', { name: /gerar sugestão/i })).toBeInTheDocument();
  });

  it('falha da IA vira aviso e o caminho manual continua aberto', async () => {
    // Sem resposta mapeada para o endpoint: o stub devolve 503.
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /gerar sugestão/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/IA fora do ar/i);
    expect(screen.getByRole('button', { name: /gerar sugestão/i })).toBeEnabled();
  });

  it('envia apenas o contexto preenchido, nada a mais', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByText(/acrescentar dados da avaliação/i));
    await usuario.type(screen.getByLabelText(/regiões do corpo/i), 'Cervical');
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

    expect(screen.getByText(/a partir das informações enviadas/i)).toBeInTheDocument();
  });

  /**
   * Fetch que so termina quando a requisicao e abortada — como a IA real
   * quando o provedor demora. A primeira chamada ao plano fica pendurada;
   * as seguintes respondem normalmente.
   */
  function segurarPrimeiraSugestao() {
    const fetchPadrao = globalThis.fetch;
    let segurou = false;
    vi.stubGlobal(
      'fetch',
      vi.fn((url: string, init?: RequestInit) => {
        const caminho = new URL(url, 'http://localhost').pathname;
        if (caminho === '/api/ia/sugestoes/plano' && !segurou) {
          segurou = true;
          return new Promise<Response>((_, rejeitar) => {
            init?.signal?.addEventListener('abort', () =>
              rejeitar(new DOMException('The operation was aborted.', 'AbortError')),
            );
          });
        }
        return fetchPadrao(url, init);
      }),
    );
  }

  it('cancelar encerra o carregamento sem mostrar erro', async () => {
    segurarPrimeiraSugestao();
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /gerar sugestão/i }));
    expect(await screen.findByText(/a ia está gerando a sugestão/i)).toBeInTheDocument();

    await usuario.click(screen.getByRole('button', { name: /cancelar sugestão da ia/i }));

    expect(screen.queryByText(/a ia está gerando a sugestão/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /gerar sugestão/i })).toBeEnabled();
  });

  it('depois de cancelar, uma nova geracao chega e e exibida', async () => {
    respostas.set('/api/ia/sugestoes/plano', SUGESTAO);
    segurarPrimeiraSugestao();
    montar();
    const usuario = userEvent.setup();

    await usuario.click(await screen.findByRole('button', { name: /gerar sugestão/i }));
    await usuario.click(await screen.findByRole('button', { name: /cancelar sugestão da ia/i }));
    await gerar(usuario);

    expect(screen.getByText('1 a 2 sessões por semana')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('sem modalidade e sem regiao, mostra o resto sem campo vazio nem regiao inventada', async () => {
    respostas.set('/api/ia/sugestoes/plano', {
      ...SUGESTAO,
      terapia: {
        ...SUGESTAO.terapia,
        modalidade: null,
        regioes: [],
        pontosDeAtencao: ['Localização não informada — confirmar na avaliação presencial'],
      },
    });
    montar();
    const usuario = userEvent.setup();

    await gerar(usuario);

    expect(screen.getByRole('heading', { name: 'Terapia indicada' })).toBeInTheDocument();
    expect(screen.getByText(/Reduzir tensão cervical/)).toBeInTheDocument();
    expect(screen.queryByText(/^Regiões:/)).not.toBeInTheDocument();
    expect(screen.getByText(/localização não informada/i)).toBeInTheDocument();
    expect(screen.queryByText('null')).not.toBeInTheDocument();
  });
});
