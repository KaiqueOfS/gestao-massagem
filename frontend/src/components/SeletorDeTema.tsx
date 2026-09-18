import { useEffect, useState } from 'react';
import { aplicarTema, lerTema, temaEfetivo, type Tema } from '../lib/tema';

/**
 * Alterna entre claro e escuro.
 *
 * Um botão, não um menu de três opções: a terapeuta quer trocar o tema, não
 * configurar uma preferência. O estado "sistema" continua sendo o padrão de
 * quem nunca clicou — clicar apenas fixa o oposto do que está na tela.
 */
export function SeletorDeTema() {
  const [tema, setTema] = useState<Tema>(() => lerTema());
  const atual = temaEfetivo(tema);

  // Com o tema em "sistema", acompanhar a mudança do sistema operacional em
  // tempo real (o usuário trocou para o modo noturno com a aba aberta).
  useEffect(() => {
    if (tema !== 'sistema') return;
    // matchMedia nao existe em todo ambiente (jsdom, webviews antigas). Sem
    // a guarda, a casca inteira da aplicacao cai por causa do seletor.
    const consulta = window.matchMedia?.('(prefers-color-scheme: dark)');
    if (!consulta?.addEventListener) return;

    const aoMudar = () => setTema('sistema');
    consulta.addEventListener('change', aoMudar);
    return () => consulta.removeEventListener('change', aoMudar);
  }, [tema]);

  function alternar() {
    const proximo: Tema = atual === 'escuro' ? 'claro' : 'escuro';
    aplicarTema(proximo);
    setTema(proximo);
  }

  const proximoRotulo = atual === 'escuro' ? 'claro' : 'escuro';

  return (
    <button
      type="button"
      className="seletor-tema"
      onClick={alternar}
      aria-label={`Mudar para o tema ${proximoRotulo}`}
      title={`Tema ${atual}. Clique para usar o ${proximoRotulo}.`}
    >
      {atual === 'escuro' ? <IconeSol /> : <IconeLua />}
      <span className="seletor-tema-rotulo">Tema {proximoRotulo}</span>
    </button>
  );
}

function IconeSol() {
  return (
    <svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true">
      <circle cx="8" cy="8" r="3.2" stroke="currentColor" strokeWidth="1.3" />
      <path
        d="M8 1.4v1.4M8 13.2v1.4M14.6 8h-1.4M2.8 8H1.4M12.7 3.3l-1 1M4.3 11.7l-1 1M12.7 12.7l-1-1M4.3 4.3l-1-1"
        stroke="currentColor"
        strokeWidth="1.3"
        strokeLinecap="round"
      />
    </svg>
  );
}

function IconeLua() {
  return (
    <svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true">
      <path
        d="M13.5 9.6A5.8 5.8 0 0 1 6.4 2.5a5.8 5.8 0 1 0 7.1 7.1Z"
        stroke="currentColor"
        strokeWidth="1.3"
        strokeLinejoin="round"
      />
    </svg>
  );
}
