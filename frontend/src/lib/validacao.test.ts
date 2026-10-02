import { describe, expect, it } from 'vitest';
import { nascimentoValido, nomeNormalizado, telefoneValido } from './validacao';

describe('telefoneValido', () => {
  it.each([
    '(11) 98888-1234',
    '11988881234',
    '+55 11 98888-1234',
    '(21) 3333-4444',
    '0800 123 4567',
    '11 9.8888-1234',
    '',
    '   ',
  ])('aceita %j', (telefone) => {
    expect(telefoneValido(telefone)).toBe(true);
  });

  it.each(['abc', '123', '1234567', '(11) 9999-xxxx', '1234567890123456', 'telefone', '11 98888 1234 ramal 5'])(
    'recusa %j',
    (telefone) => {
      expect(telefoneValido(telefone)).toBe(false);
    },
  );
});

describe('nascimentoValido', () => {
  it('vazio e permitido; passado tambem; hoje e futuro nao', () => {
    expect(nascimentoValido('', '2026-03-10')).toBe(true);
    expect(nascimentoValido('1988-04-12', '2026-03-10')).toBe(true);
    expect(nascimentoValido('2026-03-10', '2026-03-10')).toBe(false);
    expect(nascimentoValido('2999-01-01', '2026-03-10')).toBe(false);
  });
});

describe('nomeNormalizado (alerta de homonimo)', () => {
  it('ignora acento, caixa e espacos sobrando', () => {
    expect(nomeNormalizado('  JOSÉ   da Conceição ')).toBe(nomeNormalizado('jose da conceicao'));
  });

  it('nomes diferentes continuam diferentes', () => {
    expect(nomeNormalizado('Ana Souza')).not.toBe(nomeNormalizado('Ana Sousa'));
  });
});
