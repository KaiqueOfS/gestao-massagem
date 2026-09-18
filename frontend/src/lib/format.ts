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
  'marco',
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
  'terca-feira',
  'quarta-feira',
  'quinta-feira',
  'sexta-feira',
  'sabado',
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

/** Data de hoje em "AAAA-MM-DD", no fuso local. */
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
