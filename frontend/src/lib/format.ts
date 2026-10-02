/*
 * Formatacao para leitura humana, em pt-BR.
 *
 * Datas da API sao strings ISO de data pura ("2026-08-15"). Passar isso a
 * new Date() as interpreta como UTC e, em fuso negativo, o dia volta um —
 * a sessao de 15/08 apareceria como 14/08. Por isso as funcoes de data
 * montam a data a partir dos componentes, sem passar por UTC.
 */

const MESES = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
];

const MESES_CURTOS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

const DIAS_SEMANA = [
  'domingo',
  'segunda-feira',
  'terça-feira',
  'quarta-feira',
  'quinta-feira',
  'sexta-feira',
  'sábado',
];

/** Converte "2026-08-15" em Date local, sem deslocamento de fuso. */
export function paraDataLocal(iso: string): Date {
  const [ano, mes, dia] = iso.split('-').map(Number);
  return new Date(ano, mes - 1, dia);
}

/** "2026-08-15" -> "15/08/2026" */
export function formatarData(iso: string): string {
  const [ano, mes, dia] = iso.split('-');
  return `${dia}/${mes}/${ano}`;
}

/** "2026-08-15" -> "15 de agosto de 2026" */
export function formatarDataExtenso(iso: string): string {
  const d = paraDataLocal(iso);
  return `${d.getDate()} de ${MESES[d.getMonth()]} de ${d.getFullYear()}`;
}

/** "2026-08-15" -> "15 de agosto" */
export function formatarDiaMes(iso: string): string {
  const d = paraDataLocal(iso);
  return `${d.getDate()} de ${MESES[d.getMonth()]}`;
}

/**
 * Data lida como a terapeuta fala: "Hoje", "Amanhã", "Ontem" — e o dia do
 * mês a partir dai ("18 de setembro"). Poupa a conta de cabeça.
 */
export function dataRelativa(iso: string, hoje: string = hojeIso()): string {
  const diferencaDias = Math.round(
    (paraDataLocal(iso).getTime() - paraDataLocal(hoje).getTime()) / 86_400_000,
  );
  if (diferencaDias === 0) return 'Hoje';
  if (diferencaDias === 1) return 'Amanhã';
  if (diferencaDias === -1) return 'Ontem';
  return formatarDiaMes(iso);
}

const DIAS_CURTOS = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sáb'];

/** Versao compacta para colunas estreitas: "Hoje", "Amanhã", "dom 20/09". */
export function dataRelativaCurta(iso: string, hoje: string = hojeIso()): string {
  const relativa = dataRelativa(iso, hoje);
  if (relativa === 'Hoje' || relativa === 'Amanhã' || relativa === 'Ontem') return relativa;
  const d = paraDataLocal(iso);
  return `${DIAS_CURTOS[d.getDay()]} ${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}`;
}

/** Primeira letra maiuscula, o resto intacto ("sexta-feira" -> "Sexta-feira"). */
export function capitalizar(texto: string): string {
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** "2026-08-15" -> { dia: "15", mes: "ago" } */
export function partesData(iso: string): { dia: string; mes: string } {
  const d = paraDataLocal(iso);
  return { dia: String(d.getDate()), mes: MESES_CURTOS[d.getMonth()] };
}

export function diaDaSemana(iso: string): string {
  return DIAS_SEMANA[paraDataLocal(iso).getDay()];
}

export function nomeDoMes(mes: number): string {
  return MESES[mes];
}

/** "09:00:00" -> "09:00" */
export function formatarHora(hora: string): string {
  return hora.slice(0, 5);
}

/** Hora final a partir do inicio e da duracao: "09:00:00" + 90 -> "10:30" */
export function horaFinal(hora: string, duracaoMinutos: number): string {
  const [h, m] = hora.split(':').map(Number);
  const total = h * 60 + m + duracaoMinutos;
  const hh = String(Math.floor(total / 60) % 24).padStart(2, '0');
  const mm = String(total % 60).padStart(2, '0');
  return `${hh}:${mm}`;
}

/** 90 -> "1h30" | 60 -> "1h" | 45 -> "45min" */
export function formatarDuracao(minutos: number | null): string {
  if (minutos == null) return '—';
  const h = Math.floor(minutos / 60);
  const m = minutos % 60;
  if (h === 0) return `${m}min`;
  return m === 0 ? `${h}h` : `${h}h${String(m).padStart(2, '0')}`;
}

const MOEDA = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function formatarMoeda(valor: number): string {
  return MOEDA.format(valor);
}

/**
 * Le um valor digitado em reais. Aceita "180", "180,50", "1.800,00",
 * "1800.50" e "R$ 1.800". Com virgula, os pontos sao milhar; sem virgula, um
 * ponto seguido de exatamente tres digitos em grupos ("1.800", "12.000") e
 * milhar — senao e decimal. Devolve NaN quando nao ha numero.
 */
export function lerValorEmReais(texto: string): number {
  const limpo = texto.replace(/R\$|\s/g, '');
  if (!limpo) return Number.NaN;
  if (limpo.includes(',')) return Number(limpo.replace(/\./g, '').replace(',', '.'));
  if (/^\d{1,3}(\.\d{3})+$/.test(limpo)) return Number(limpo.replace(/\./g, ''));
  return Number(limpo);
}

/** Data de hoje em "AAAA-MM-DD", no fuso local. */
/**
 * A sessao ja comecou? So depois disso ela pode ser concluida (o backend
 * confere de novo, no relogio de Sao Paulo; esta checagem so evita oferecer
 * um botao que sera recusado). `hora` aceita "HH:mm" ou "HH:mm:ss".
 */
export function sessaoJaComecou(data: string, hora: string, agora: Date = new Date()): boolean {
  const hhmm = hora.slice(0, 5);
  return new Date(`${data}T${hhmm}:00`).getTime() <= agora.getTime();
}

export function hojeIso(): string {
  return paraIso(new Date());
}

export function paraIso(data: Date): string {
  const ano = data.getFullYear();
  const mes = String(data.getMonth() + 1).padStart(2, '0');
  const dia = String(data.getDate()).padStart(2, '0');
  return `${ano}-${mes}-${dia}`;
}

/** Mes de referencia em "AAAA-MM", formato aceito pelo endpoint de resumo. */
export function paraMesIso(data: Date): string {
  return `${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, '0')}`;
}

export function idade(dataNascimento: string | null): number | null {
  if (!dataNascimento) return null;
  const nasc = paraDataLocal(dataNascimento);
  const hoje = new Date();
  let anos = hoje.getFullYear() - nasc.getFullYear();
  const mesDiff = hoje.getMonth() - nasc.getMonth();
  if (mesDiff < 0 || (mesDiff === 0 && hoje.getDate() < nasc.getDate())) {
    anos--;
  }
  return anos;
}

export function iniciais(nome: string): string {
  return nome.trim().charAt(0).toUpperCase() || '?';
}

/** Telefone brasileiro: "11998743322" -> "(11) 99874-3322" */
export function formatarTelefone(telefone: string | null): string {
  if (!telefone) return '—';
  const digitos = telefone.replace(/\D/g, '');
  if (digitos.length === 11) {
    return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 7)}-${digitos.slice(7)}`;
  }
  if (digitos.length === 10) {
    return `(${digitos.slice(0, 2)}) ${digitos.slice(2, 6)}-${digitos.slice(6)}`;
  }
  return telefone;
}
