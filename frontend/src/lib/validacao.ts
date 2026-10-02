/**
 * Validacoes de formulario que espelham as do backend (a fonte de verdade e o
 * backend; aqui so se evita a ida e volta para dizer o obvio). Se mudar uma
 * regra, mude as duas: Telefone.java e CadastrarClienteRequest.java.
 */

/**
 * Telefone: 8 a 15 digitos, aceitando espacos, parenteses, hifen, ponto e "+".
 * Deliberadamente frouxo — recusa "abc" e "123", nao impoe um padrao nacional.
 * Vazio e permitido (campo opcional).
 */
const TELEFONE = /^$|^(?=(?:\D*\d){8,15}\D*$)[+()\d\s.-]+$/;

export function telefoneValido(telefone: string): boolean {
  return TELEFONE.test(telefone.trim());
}

export const MENSAGEM_TELEFONE =
  'Telefone inválido. Use apenas números, espaços, ( ) - + e entre 8 e 15 dígitos.';

/** Nascimento nao pode ser futuro. `hoje` e "AAAA-MM-DD". Vazio e permitido. */
export function nascimentoValido(nascimento: string, hoje: string): boolean {
  return nascimento === '' || nascimento < hoje;
}

export const MENSAGEM_NASCIMENTO = 'A data de nascimento precisa ser anterior a hoje.';

/** Comparacao de nomes para o alerta de homonimo: sem acento, caixa nem espaco sobrando. */
export function nomeNormalizado(nome: string): string {
  return nome
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim();
}
