import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { violacoesDeAcessibilidade } from '../test/axe';
import { ProvedorDeAutenticacao } from './AuthContext';
import { LoginPage, destinoSeguro } from './LoginPage';

describe('destinoSeguro: para onde voltar depois do login', () => {
  it.each(['/', '/agenda', '/clientes/abc-123', '/clientes/abc?aba=plano', '/faturamento'])(
    'aceita o caminho interno %j',
    (caminho) => {
      expect(destinoSeguro(caminho)).toBe(caminho);
    },
  );

  it.each([
    '//evil.example',
    '/\\evil.example',
    '/\\\\evil.example',
    'https://evil.example',
    'javascript:alert(1)',
    'evil.example',
    '',
    '/ok\\depois',
    '/com\nquebra',
    '/com\tcontrole',
  ])('troca o destino %j pela pagina inicial', (caminho) => {
    expect(destinoSeguro(caminho)).toBe('/');
  });

  it.each([undefined, null, 42, {}, ['/agenda']])('ignora valor que nao e texto (%j)', (valor) => {
    expect(destinoSeguro(valor)).toBe('/');
  });
});

describe('LoginPage', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => localStorage.clear());

  function montar(estado?: unknown) {
    return render(
      <MemoryRouter
        initialEntries={[{ pathname: '/login', state: estado }]}
        future={{ v7_startTransition: true, v7_relativeSplatPath: true }}
      >
        <ProvedorDeAutenticacao>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/" element={<p>pagina inicial</p>} />
            <Route path="/agenda" element={<p>agenda</p>} />
            <Route path="*" element={<p>outra</p>} />
          </Routes>
        </ProvedorDeAutenticacao>
      </MemoryRouter>,
    );
  }

  function logado() {
    localStorage.setItem(
      'terapia.sessao',
      JSON.stringify({ accessToken: 't', refreshToken: 'r', nome: 'T', email: 'e@e.com' }),
    );
  }

  it('ja autenticada, volta para onde estava', () => {
    logado();
    montar({ de: '/agenda' });
    expect(screen.getByText('agenda')).toBeInTheDocument();
  });

  it('um destino externo no estado da navegacao nunca e seguido', () => {
    logado();
    montar({ de: '//evil.example' });
    expect(screen.getByText('pagina inicial')).toBeInTheDocument();
  });

  it('mostra a marca atual do produto e nao o nome antigo', () => {
    montar();
    expect(document.body.textContent).toContain('Gestão Massagem');
    expect(document.body.textContent).not.toMatch(/\bTerapia\b/);
  });

  it('acessibilidade: tela de login sem violacoes WCAG detectaveis', async () => {
    const { container } = montar();
    expect(await violacoesDeAcessibilidade(container)).toEqual([]);
  });
});
