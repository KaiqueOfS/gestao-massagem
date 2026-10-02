import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { inicializarTema } from './lib/tema';
// Fontes servidas pelo proprio app (pacotes @fontsource), so o subconjunto latino
// — cobre todo o portugues. Antes vinham do Google Fonts: uma requisicao de
// terceiro que bloqueava a renderizacao e enviava o IP da terapeuta ao Google.
import '@fontsource/cormorant-garamond/latin-300.css';
import '@fontsource/cormorant-garamond/latin-300-italic.css';
import '@fontsource/cormorant-garamond/latin-400.css';
import '@fontsource/cormorant-garamond/latin-400-italic.css';
import '@fontsource/cormorant-garamond/latin-600.css';
import '@fontsource/inter/latin-300.css';
import '@fontsource/inter/latin-400.css';
import '@fontsource/inter/latin-500.css';
import '@fontsource/inter/latin-600.css';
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
