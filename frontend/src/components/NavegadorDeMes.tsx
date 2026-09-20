import { IconeAnterior, IconeProximo } from './Icones';
import { nomeDoMes } from '../lib/format';

/**
 * Troca de mes: anterior, o mes em texto, proximo — e a volta para o mes
 * atual quando se esta longe dele. Mesma forma em toda tela que navega por
 * mes, para que o gesto aprendido numa sirva na outra.
 */
export function NavegadorDeMes({
  mes,
  aoMudar,
}: {
  /** Primeiro dia do mes exibido. */
  mes: Date;
  aoMudar: (mes: Date) => void;
}) {
  const agora = new Date();
  const ehMesAtual = mes.getFullYear() === agora.getFullYear() && mes.getMonth() === agora.getMonth();

  function deslocar(delta: number) {
    aoMudar(new Date(mes.getFullYear(), mes.getMonth() + delta, 1));
  }

  return (
    <div className="navegador-mes" role="group" aria-label="Mês exibido">
      <button type="button" className="btn btn-secondary btn-sm btn-icone" onClick={() => deslocar(-1)} aria-label="Mês anterior">
        <IconeAnterior />
      </button>
      <span className="navegador-mes-rotulo" aria-live="polite">
        {nomeDoMes(mes.getMonth())} de {mes.getFullYear()}
      </span>
      <button type="button" className="btn btn-secondary btn-sm btn-icone" onClick={() => deslocar(1)} aria-label="Próximo mês">
        <IconeProximo />
      </button>
      {!ehMesAtual && (
        <button
          type="button"
          className="btn btn-ghost btn-sm"
          onClick={() => aoMudar(new Date(agora.getFullYear(), agora.getMonth(), 1))}
        >
          Mês atual
        </button>
      )}
    </div>
  );
}
