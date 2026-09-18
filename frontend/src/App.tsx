import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import type { ReactElement } from 'react';
import { ProvedorDeAutenticacao, useAuth } from './auth/AuthContext';
import { LoginPage } from './auth/LoginPage';
import { AppShell } from './components/AppShell';
import { LimiteDeErro } from './components/LimiteDeErro';
import { ProvedorDeAvisos } from './components/Toast';
import { AgendaPage } from './pages/AgendaPage';
import { ClienteDetalhePage } from './pages/ClienteDetalhePage';
import { ClientesPage } from './pages/ClientesPage';
import { DashboardPage } from './pages/DashboardPage';
import { FaturamentoPage } from './pages/FaturamentoPage';

/**
 * Guarda de rota. O backend valida todo pedido de qualquer forma — isto e
 * so a camada de navegacao, para nao abrir uma tela que vai falhar.
 */
function Protegida({ children }: { children: ReactElement }) {
  const { autenticado } = useAuth();
  const location = useLocation();

  if (!autenticado) {
    // Guarda de onde veio para voltar ali depois do login.
    return <Navigate to="/login" replace state={{ de: location.pathname }} />;
  }
  return children;
}

export function App() {
  return (
    <LimiteDeErro>
      <ProvedorDeAvisos>
        <ProvedorDeAutenticacao>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route
              element={
                <Protegida>
                  <AppShell />
                </Protegida>
              }
            >
              <Route index element={<DashboardPage />} />
              <Route path="agenda" element={<AgendaPage />} />
              <Route path="clientes" element={<ClientesPage />} />
              <Route path="clientes/:id" element={<ClienteDetalhePage />} />
              <Route path="faturamento" element={<FaturamentoPage />} />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </ProvedorDeAutenticacao>
      </ProvedorDeAvisos>
    </LimiteDeErro>
  );
}
