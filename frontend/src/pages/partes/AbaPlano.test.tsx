import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProvedorDeAvisos } from '../../components/Toast';
import type { Cliente } from '../../lib/types';
import { AbaPlano } from './AbaPlano';

/**
 * O plano terapeutico de ponta a ponta na tela: texto manual, sugestao da IA
 * usada por partes, desfazer e o que chega ao backend. E aqui que a regra "a
 * IA sugere, a profissional decide" vira dado gravado — ou deixa de virar.
 */

const CLIENTE: Cliente = {
  id: 'c1',
  nome: 'Claudia Mendes',
  dataNascimento: null,
  telefone: null,
  email: null,
  sexo: null,
  profissao: null,
  queixaPrincipal: 'Dor cervical ao fim do dia',
  condicoesSaude: null,
  medicamentos: null,
  observacoes: null,
  tipoAtendimento: 'AVULSO',
  ativo: true,
  createdAt: '2026-09-01T10:00:00Z',
} as Cliente;

const SUGESTAO = {
  frequencia: '1 a 2 sessões por semana',
  terapia: {
    modalidade: 'Liberação miofascial',
    objetivo: 'Reduzir tensão cervical',
    tecnicas: ['Pompage'],
    regioes: ['Cervical'],
    duracaoSugerida: 'Reavaliar após 4 sessões',
    justificativa: 'Dor relatada',
    pontosDeAtencao: [],
    alternativas: [],
  },
  metas: ['Reduzir a dor'],
  modelo: 'teste',
  geradoEm: '2026-09-18T10:00:00Z',
  aviso: 'Sugestão gerada por IA. Revise antes de aplicar.',
};

describe('AbaPlano com sugestão da IA', () => {
  let criacoes: Record<string, unknown>[] = [];

  beforeEach(() => {
    criacoes = [];
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string, init?: RequestInit) => {
        const caminho = new URL(url, 'http://localhost').pathname;
        const responder = (corpo: unknown, status = 200) =>
          new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } });

        if (caminho === '/api/ia/status') return responder({ disponivel: true, motivo: null });
        if (caminho === '/api/ia/sugestoes/plano') return responder(SUGESTAO);
        if (caminho === '/api/clientes/c1/planos' && init?.method === 'POST') {
          const corpo = JSON.parse(init.body as string);
          criacoes.push(corpo);
          // Latencia real: o segundo clique chega antes da resposta.
          await new Promise((r) => setTimeout(r, 50));
          return responder({ id: `p${criacoes.length}`, ...corpo, createdAt: '2026-09-18T10:00:00Z' }, 201);
        }
        if (caminho === '/api/clientes/c1/planos') return responder([]);
        return responder({ message: 'nao mapeado' }, 404);
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    localStorage.clear();
  });

  async function abrirEditorEGerar(usuario: ReturnType<typeof userEvent.setup>) {
    render(
      <ProvedorDeAvisos>
        <AbaPlano cliente={CLIENTE} />
      </ProvedorDeAvisos>,
    );
    await usuario.click(await screen.findByRole('button', { name: 'Criar plano' }));
    const dialogo = await screen.findByRole('dialog');
    return { dialogo, gerar: () => usuario.click(within(dialogo).getByRole('button', { name: /gerar sugestão/i })) };
  }

  it('usar a terapia acrescenta a conduta sem apagar o texto manual e marca o campo como vindo da IA', async () => {
    const usuario = userEvent.setup();
    const { dialogo, gerar } = await abrirEditorEGerar(usuario);

    const conduta = within(dialogo).getByLabelText(/conduta \/ plano/i);
    await usuario.type(conduta, 'Calor local antes.');
    await within(dialogo).findByRole('button', { name: /gerar sugestão/i });
    await gerar();
    await within(dialogo).findByText(/gerada por ia — revise antes de aplicar/i);

    // Gerar nao mexe em nada.
    expect(conduta).toHaveValue('Calor local antes.');
    expect(within(dialogo).getByLabelText('Terapia indicada')).toHaveValue('');

    await usuario.click(within(dialogo).getByRole('button', { name: /usar terapia indicada/i }));

    expect(within(dialogo).getByLabelText('Terapia indicada')).toHaveValue('Liberação miofascial');
    expect((conduta as HTMLTextAreaElement).value.startsWith('Calor local antes.\nObjetivo:')).toBe(true);
    expect(within(dialogo).getByLabelText('Terapia indicada')).toHaveAccessibleDescription(
      /texto sugerido pela ia/i,
    );
  });

  it('desfazer recusa apagar o que a profissional editou depois de usar', async () => {
    const usuario = userEvent.setup();
    const { dialogo, gerar } = await abrirEditorEGerar(usuario);
    await within(dialogo).findByRole('button', { name: /gerar sugestão/i });
    await gerar();
    await within(dialogo).findByText(/gerada por ia — revise antes de aplicar/i);

    await usuario.click(within(dialogo).getByRole('button', { name: /usar terapia indicada/i }));
    const terapia = within(dialogo).getByLabelText('Terapia indicada');
    await usuario.type(terapia, ' (ajustada)');
    await usuario.click(within(dialogo).getByRole('button', { name: /desfazer/i }));

    expect(terapia).toHaveValue('Liberação miofascial (ajustada)');
    expect(within(dialogo).getByText(/foi editado depois de usar a sugestão/i)).toBeInTheDocument();
  });

  it('desfazer sem edicao restaura o campo e o plano volta a ser manual', async () => {
    const usuario = userEvent.setup();
    const { dialogo, gerar } = await abrirEditorEGerar(usuario);
    await within(dialogo).findByRole('button', { name: /gerar sugestão/i });
    await gerar();
    await within(dialogo).findByText(/gerada por ia — revise antes de aplicar/i);

    await usuario.click(within(dialogo).getByRole('button', { name: /usar frequência/i }));
    expect(within(dialogo).getByLabelText('Frequência recomendada')).toHaveValue('1 a 2 sessões por semana');
    await usuario.click(within(dialogo).getByRole('button', { name: /desfazer/i }));
    expect(within(dialogo).getByLabelText('Frequência recomendada')).toHaveValue('');

    await usuario.click(within(dialogo).getByRole('button', { name: 'Salvar plano' }));
    await waitFor(() => expect(criacoes).toHaveLength(1));
    expect(criacoes[0].origem).toBe('MANUAL');
  });

  it('grava a origem como sugestao revisada e envia uma vez so, mesmo com clique duplo', async () => {
    const usuario = userEvent.setup();
    const { dialogo, gerar } = await abrirEditorEGerar(usuario);
    await within(dialogo).findByRole('button', { name: /gerar sugestão/i });
    await gerar();
    await within(dialogo).findByText(/gerada por ia — revise antes de aplicar/i);
    await usuario.click(within(dialogo).getByRole('button', { name: /usar frequência/i }));

    const salvar = within(dialogo).getByRole('button', { name: 'Salvar plano' });
    await usuario.dblClick(salvar);

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(criacoes).toHaveLength(1);
    expect(criacoes[0]).toMatchObject({
      queixaPrincipal: 'Dor cervical ao fim do dia',
      frequenciaRecomendada: '1 a 2 sessões por semana',
      origem: 'SUGESTAO_IA_REVISADA',
    });
  });

  it('o plano pode ser escrito inteiramente a mao, sem tocar na IA', async () => {
    const usuario = userEvent.setup();
    const { dialogo } = await abrirEditorEGerar(usuario);

    await usuario.click(within(dialogo).getByRole('button', { name: 'Quinzenal' }));
    await usuario.type(within(dialogo).getByLabelText('Terapia indicada'), 'Drenagem');
    await usuario.click(within(dialogo).getByRole('button', { name: 'Salvar plano' }));

    await waitFor(() => expect(criacoes).toHaveLength(1));
    expect(criacoes[0]).toMatchObject({ frequenciaRecomendada: 'Quinzenal', terapiaIndicada: 'Drenagem', origem: 'MANUAL' });
  });

  it('com a IA disponivel, o plano vazio oferece o rascunho da IA', async () => {
    render(
      <ProvedorDeAvisos>
        <AbaPlano cliente={CLIENTE} />
      </ProvedorDeAvisos>,
    );

    expect(await screen.findByText(/a ia pode sugerir um rascunho/i)).toBeInTheDocument();
  });

  it('com a IA desligada, o plano vazio nao promete uma sugestao que nao vai aparecer', async () => {
    const fetchPadrao = globalThis.fetch;
    vi.stubGlobal(
      'fetch',
      vi.fn((url: string, init?: RequestInit) =>
        new URL(url, 'http://localhost').pathname === '/api/ia/status'
          ? Promise.resolve(
              new Response(JSON.stringify({ disponivel: false, motivo: 'Não configurada' }), {
                status: 200,
                headers: { 'Content-Type': 'application/json' },
              }),
            )
          : fetchPadrao(url, init),
      ),
    );
    render(
      <ProvedorDeAvisos>
        <AbaPlano cliente={CLIENTE} />
      </ProvedorDeAvisos>,
    );

    expect(await screen.findByText(/registre a queixa, o nível de dor/i)).toBeInTheDocument();
    expect(screen.queryByText(/a ia pode sugerir/i)).not.toBeInTheDocument();
  });
});
