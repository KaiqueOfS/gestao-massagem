import { describe, expect, it } from 'vitest';
import {
  capitalizar,
  dataRelativa,
  dataRelativaCurta,
  formatarData,
  formatarDataExtenso,
  formatarDuracao,
  formatarHora,
  formatarMoeda,
  formatarTelefone,
  horaFinal,
  idade,
  paraDataLocal,
  lerValorEmReais,
  paraIso,
  paraMesIso,
} from './format';

describe('formatacao de datas', () => {
  /**
   * O erro classico: new Date('2026-08-15') e lido como UTC e, em fuso
   * negativo, volta para 14/08. A agenda inteira ficaria um dia deslocada.
   */
  it('nao desloca o dia por causa do fuso', () => {
    const d = paraDataLocal('2026-08-15');
    expect(d.getDate()).toBe(15);
    expect(d.getMonth()).toBe(7);
    expect(d.getFullYear()).toBe(2026);
  });

  it('formata data no padrao brasileiro', () => {
    expect(formatarData('2026-08-15')).toBe('15/08/2026');
    expect(formatarData('2026-01-01')).toBe('01/01/2026');
  });

  it('formata data por extenso', () => {
    expect(formatarDataExtenso('2026-08-15')).toBe('15 de agosto de 2026');
  });

  it('converte Date para ISO local sem passar por UTC', () => {
    // 23h de 31/12 em fuso negativo viraria 01/01 do ano seguinte se
    // passasse por toISOString().
    expect(paraIso(new Date(2026, 11, 31, 23, 30))).toBe('2026-12-31');
  });

  it('monta o mes de referencia com dois digitos', () => {
    expect(paraMesIso(new Date(2026, 0, 5))).toBe('2026-01');
    expect(paraMesIso(new Date(2026, 9, 5))).toBe('2026-10');
  });
});

describe('formatacao de horario', () => {
  it('corta os segundos da hora', () => {
    expect(formatarHora('09:00:00')).toBe('09:00');
    expect(formatarHora('14:30:00')).toBe('14:30');
  });

  it('calcula a hora final a partir da duracao', () => {
    expect(horaFinal('09:00:00', 60)).toBe('10:00');
    expect(horaFinal('09:00:00', 90)).toBe('10:30');
    expect(horaFinal('23:00:00', 45)).toBe('23:45');
  });

  it('formata duracao de forma legivel', () => {
    expect(formatarDuracao(45)).toBe('45min');
    expect(formatarDuracao(60)).toBe('1h');
    expect(formatarDuracao(90)).toBe('1h30');
    expect(formatarDuracao(null)).toBe('—');
  });
});

describe('formatacao de valores e contatos', () => {
  it('formata moeda em reais', () => {
    // O separador do Intl e um espaco nao quebravel; normalizamos para comparar.
    expect(formatarMoeda(200).replace(/ /g, ' ')).toBe('R$ 200,00');
    expect(formatarMoeda(1234.5).replace(/ /g, ' ')).toBe('R$ 1.234,50');
  });

  it('formata telefone com e sem nono digito', () => {
    expect(formatarTelefone('11998743322')).toBe('(11) 99874-3322');
    expect(formatarTelefone('1132334455')).toBe('(11) 3233-4455');
    expect(formatarTelefone(null)).toBe('—');
  });

  it('calcula idade considerando o mes e o dia', () => {
    const hoje = new Date();
    const fezAniversario = new Date(hoje.getFullYear() - 30, hoje.getMonth(), hoje.getDate());
    expect(idade(paraIso(fezAniversario))).toBe(30);

    const fazAmanha = new Date(hoje.getFullYear() - 30, hoje.getMonth(), hoje.getDate() + 1);
    expect(idade(paraIso(fazAmanha))).toBe(29);

    expect(idade(null)).toBeNull();
  });
});

describe('lerValorEmReais', () => {
  it('entende virgula decimal e ponto de milhar', () => {
    expect(lerValorEmReais('180')).toBe(180);
    expect(lerValorEmReais('180,50')).toBe(180.5);
    expect(lerValorEmReais('1.800,00')).toBe(1800);
    expect(lerValorEmReais('R$ 2.160,00')).toBe(2160);
  });

  it('"1.800" sem virgula e milhar, nunca R$ 1,80', () => {
    expect(lerValorEmReais('1.800')).toBe(1800);
    expect(lerValorEmReais('12.000')).toBe(12000);
  });

  it('ponto sem grupo de milhar e decimal', () => {
    expect(lerValorEmReais('1800.50')).toBe(1800.5);
    expect(lerValorEmReais('0.5')).toBe(0.5);
  });

  it('texto vazio ou sem numero vira NaN', () => {
    expect(lerValorEmReais('')).toBeNaN();
    expect(lerValorEmReais('abc')).toBeNaN();
  });
});

describe('datas relativas', () => {
  it('fala hoje, amanha e ontem', () => {
    expect(dataRelativa('2026-09-18', '2026-09-18')).toBe('Hoje');
    expect(dataRelativa('2026-09-19', '2026-09-18')).toBe('Amanhã');
    expect(dataRelativa('2026-09-17', '2026-09-18')).toBe('Ontem');
    expect(dataRelativa('2026-09-25', '2026-09-18')).toBe('25 de setembro');
  });

  it('atravessa a virada do mes', () => {
    expect(dataRelativa('2026-10-01', '2026-09-30')).toBe('Amanhã');
  });

  it('versao curta cabe numa coluna estreita', () => {
    expect(dataRelativaCurta('2026-09-19', '2026-09-18')).toBe('Amanhã');
    expect(dataRelativaCurta('2026-09-20', '2026-09-18')).toBe('dom 20/09');
  });

  it('capitaliza so a primeira letra', () => {
    expect(capitalizar('sexta-feira')).toBe('Sexta-feira');
  });
});
