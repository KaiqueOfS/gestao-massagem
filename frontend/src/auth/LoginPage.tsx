import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { CampoTexto } from '../components/Campo';
import { ApiError } from '../lib/api';
import { useAuth } from './AuthContext';

export function LoginPage() {
  const { entrar, autenticado } = useAuth();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  if (autenticado) {
    const destino = (location.state as { de?: string } | null)?.de ?? '/';
    return <Navigate to={destino} replace />;
  }

  async function aoEnviar(evento: FormEvent) {
    evento.preventDefault();
    setErro(null);
    setEnviando(true);
    try {
      await entrar(email.trim(), senha);
    } catch (e) {
      // A mensagem vem do backend e e deliberadamente generica: nao revela
      // se o email existe. O bloqueio por tentativas tem mensagem propria.
      setErro(e instanceof ApiError ? e.message : 'Nao foi possivel entrar. Tente novamente.');
      setEnviando(false);
    }
  }

  return (
    <div className="login-page">
      <aside className="login-aside">
        <div>
          <p className="eyebrow" style={{ color: 'var(--nav-ativo-marca)' }}>
            Sistema de gestao
          </p>
          <h1 className="login-aside-title" style={{ marginTop: 'var(--space-6)' }}>
            Sua agenda, seus pacientes, <strong>seus registros</strong>.
          </h1>
        </div>
        <p className="login-aside-text">
          Tudo o que voce precisa para acompanhar seus atendimentos particulares, em um so lugar.
        </p>
      </aside>

      <main className="login-panel">
        <form className="login-form" onSubmit={aoEnviar} noValidate>
          <div>
            <p className="eyebrow" style={{ color: 'var(--acento)' }}>
              Terapia
            </p>
            <h2 className="login-title" style={{ marginTop: 'var(--space-2)' }}>
              Entrar na sua conta
            </h2>
          </div>

          <CampoTexto
            rotulo="E-mail"
            type="email"
            name="email"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            obrigatorio
            required
            autoFocus
          />

          <CampoTexto
            rotulo="Senha"
            type="password"
            name="senha"
            autoComplete="current-password"
            value={senha}
            onChange={(e) => setSenha(e.target.value)}
            obrigatorio
            required
          />

          {erro && (
            <p className="field-error" role="alert">
              {erro}
            </p>
          )}

          <button type="submit" className="btn btn-primary btn-block" disabled={enviando}>
            {enviando ? (
              <>
                <span className="spinner spinner-on-dark" aria-hidden="true" />
                Entrando...
              </>
            ) : (
              'Entrar'
            )}
          </button>
        </form>
      </main>
    </div>
  );
}
