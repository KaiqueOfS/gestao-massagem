import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { inicializarTema } from './lib/tema';
import './styles/tokens.css';
import './styles/base.css';
import './styles/components.css';
import './styles/layout.css';

// Antes do React montar: sem isto a tela pisca em claro antes de escurecer.
inicializarTema();

const raiz = document.getElementById('root');
if (!raiz) {
  throw new Error('Elemento #root nao encontrado no index.html.');
}

createRoot(raiz).render(
  <StrictMode>
    <BrowserRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
      <App />
    </BrowserRouter>
  </StrictMode>,
);
