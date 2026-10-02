import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // jsdom + axe-core em varios arquivos ao mesmo tempo: em maquina lenta (ou no CI) um
    // teste de interacao passa de 5 s sem estar quebrado. Teste que de fato trava continua
    // falhando, so que em 20 s.
    testTimeout: 20000,
  },
});
