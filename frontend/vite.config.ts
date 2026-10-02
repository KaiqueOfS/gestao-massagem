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
    // Processos de teste em paralelo: o padrao do Vitest e "quase todos os nucleos", e jsdom +
    // axe-core + formularios grandes em 5-6 processos ao mesmo tempo oversubscrevem a CPU. Medido
    // aqui (6 nucleos, maquina quieta, limite padrao de 5 s): padrao = 3 de 3 execucoes com uma
    // falha por timeout, cada vez em um teste diferente; 3 processos = 1 falha em 3; 2 processos =
    // 3 de 3 verdes. Os testes em si nao sao lentos (o mais pesado leva ~1,9 s isolado), entao o
    // limite de 5 s foi MANTIDO — ele existe para pegar travamento — e a causa foi atacada.
    poolOptions: { forks: { minForks: 1, maxForks: 2 } },
  },
});
