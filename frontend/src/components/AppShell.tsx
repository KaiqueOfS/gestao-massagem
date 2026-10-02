import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { SeletorDeTema } from './SeletorDeTema';

/**
 * Casca da aplicacao: navegacao + area de conteudo.
 *
 * No desktop a navegacao e uma coluna fixa. Abaixo de 860px ela vira gaveta,
 * aberta por um botao na barra superior — e fecha sozinha ao navegar, para
 * nao cobrir a tela que a terapeuta acabou de abrir.
 *
 * No desktop a coluna tambem pode ser recolhida para so os icones. A escolha
 * fica salva no navegador, como o tema. Na gaveta (tablet/celular) o
 * recolhimento nao se aplica: la a navegacao ja some quando nao esta em uso.
 */

const CHAVE_RECOLHIDA = 'terapia.sidebar-recolhida';

function lerRecolhida(): boolean {
  try {
    return localStorage.getItem(CHAVE_RECOLHIDA) === '1';
  } catch {
    return false;
  }
}

function gravarRecolhida(recolhida: boolean): void {
  try {
    if (recolhida) {
      localStorage.setItem(CHAVE_RECOLHIDA, '1');
    } else {
      localStorage.removeItem(CHAVE_RECOLHIDA);
    }
  } catch {
    /* sem persistencia: a escolha vale so para esta aba */
  }
}

const ITENS = [
  { para: '/', rotulo: 'Dashboard', icone: IconeDashboard, fim: true },
  { para: '/agenda', rotulo: 'Agenda', icone: IconeAgenda },
  { para: '/clientes', rotulo: 'Clientes', icone: IconeClientes },
  { para: '/faturamento', rotulo: 'Faturamento', icone: IconeFaturamento },
];

export function AppShell() {
  const { usuario, sair } = useAuth();
  const [menuAberto, setMenuAberto] = useState(false);
  // Lido na inicializacao, nao num efeito: a casca ja nasce na largura certa,
  // sem animar do estado expandido ao recarregar a pagina.
  const [recolhida, setRecolhida] = useState(lerRecolhida);
  const location = useLocation();

  function alternarRecolhida() {
    setRecolhida((atual) => {
      gravarRecolhida(!atual);
      return !atual;
    });
  }

  useEffect(() => {
    setMenuAberto(false);
  }, [location.pathname]);

  // Escape fecha a gaveta: mesma expectativa de qualquer sobreposicao.
  useEffect(() => {
    if (!menuAberto) return;
    function aoTeclar(e: KeyboardEvent) {
      if (e.key === 'Escape') setMenuAberto(false);
    }
    document.addEventListener('keydown', aoTeclar);
    return () => document.removeEventListener('keydown', aoTeclar);
  }, [menuAberto]);

  return (
    <div className={`app-shell${recolhida ? ' app-shell-recolhida' : ''}`}>
      <a className="skip-link" href="#conteudo">
        Pular para o conteúdo
      </a>

      <header className="topbar">
        <button
          type="button"
          className="menu-btn"
          onClick={() => setMenuAberto((aberto) => !aberto)}
          aria-label={menuAberto ? 'Fechar menu' : 'Abrir menu'}
          aria-expanded={menuAberto}
          aria-controls="navegacao-principal"
        >
          <svg width="20" height="20" viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path d="M3 5h14M3 10h14M3 15h14" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
          </svg>
        </button>
        <span className="topbar-brand">Gestão Massagem</span>
        <SeletorDeTema />
      </header>

      {menuAberto && (
        <div className="drawer-backdrop" onClick={() => setMenuAberto(false)} aria-hidden="true" />
      )}

      <nav
        id="navegacao-principal"
        className={`sidebar${menuAberto ? ' sidebar-open' : ''}`}
        aria-label="Navegação principal"
      >
        <div className="sidebar-brand">
          <p className="sidebar-brand-name">Gestão Massagem</p>
          <p className="sidebar-brand-sub">Atendimentos</p>
          <button
            type="button"
            className="sidebar-recolher"
            onClick={alternarRecolhida}
            aria-label={recolhida ? 'Expandir menu lateral' : 'Recolher menu lateral'}
            aria-expanded={!recolhida}
            aria-controls="navegacao-principal"
            title={recolhida ? 'Expandir menu' : 'Recolher menu'}
          >
            <svg width="16" height="16" viewBox="0 0 16 16" fill="none" aria-hidden="true">
              <path
                d="M9.5 4 5.5 8l4 4"
                stroke="currentColor"
                strokeWidth="1.4"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </button>
        </div>

        <div className="sidebar-nav">
          {ITENS.map(({ para, rotulo, icone: Icone, fim }) => (
            <NavLink
              key={para}
              to={para}
              end={fim}
              className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
              // Recolhida, o rotulo nao aparece: a dica do navegador diz o destino.
              title={recolhida ? rotulo : undefined}
            >
              <Icone />
              <span className="nav-link-rotulo">{rotulo}</span>
            </NavLink>
          ))}
        </div>

        <div className="sidebar-footer">
          <p className="sidebar-user">{usuario?.nome}</p>
          <SeletorDeTema />
          <button
            type="button"
            className="sidebar-logout"
            onClick={() => void sair()}
            title={recolhida ? 'Sair' : undefined}
          >
            <svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true">
              <path
                d="M6 14H3.5A1.5 1.5 0 0 1 2 12.5v-9A1.5 1.5 0 0 1 3.5 2H6M10.5 11 14 8l-3.5-3M14 8H6"
                stroke="currentColor"
                strokeWidth="1.3"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
            <span className="sidebar-logout-rotulo">Sair</span>
          </button>
        </div>
      </nav>

      <main className="app-main" id="conteudo">
        <Outlet />
      </main>
    </div>
  );
}

/* Icones em linha: quatro glifos simples nao justificam uma dependencia. */

function IconeDashboard() {
  return (
    <svg className="nav-link-icon" viewBox="0 0 18 18" fill="none" aria-hidden="true">
      <rect x="2" y="2" width="6" height="7" rx="1.5" stroke="currentColor" strokeWidth="1.3" />
      <rect x="2" y="11" width="6" height="5" rx="1.5" stroke="currentColor" strokeWidth="1.3" />
      <rect x="10" y="2" width="6" height="5" rx="1.5" stroke="currentColor" strokeWidth="1.3" />
      <rect x="10" y="9" width="6" height="7" rx="1.5" stroke="currentColor" strokeWidth="1.3" />
    </svg>
  );
}

function IconeAgenda() {
  return (
    <svg className="nav-link-icon" viewBox="0 0 18 18" fill="none" aria-hidden="true">
      <rect x="2.5" y="3.5" width="13" height="12" rx="2" stroke="currentColor" strokeWidth="1.3" />
      <path d="M2.5 7.5h13M6 2v3M12 2v3" stroke="currentColor" strokeWidth="1.3" strokeLinecap="round" />
    </svg>
  );
}

function IconeClientes() {
  return (
    <svg className="nav-link-icon" viewBox="0 0 18 18" fill="none" aria-hidden="true">
      <circle cx="9" cy="6.5" r="3" stroke="currentColor" strokeWidth="1.3" />
      <path d="M3.5 15.5c0-2.8 2.5-4.5 5.5-4.5s5.5 1.7 5.5 4.5" stroke="currentColor" strokeWidth="1.3" strokeLinecap="round" />
    </svg>
  );
}

function IconeFaturamento() {
  return (
    <svg className="nav-link-icon" viewBox="0 0 18 18" fill="none" aria-hidden="true">
      <rect x="2.5" y="4.5" width="13" height="10" rx="2" stroke="currentColor" strokeWidth="1.3" />
      <path d="M2.5 8h13" stroke="currentColor" strokeWidth="1.3" />
      <path d="M5.5 11.5h3" stroke="currentColor" strokeWidth="1.3" strokeLinecap="round" />
    </svg>
  );
}
