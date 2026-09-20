import { Component, type ErrorInfo, type ReactNode } from 'react';

/**
 * Ultima linha de defesa da interface.
 *
 * Sem isto, qualquer excecao durante a renderizacao desmonta a aplicacao
 * inteira e deixa uma tela branca, sem nenhum caminho de volta — a terapeuta
 * precisaria descobrir sozinha que basta recarregar. Com o limite, o erro
 * vira uma tela com explicacao e duas saidas.
 *
 * Precisa ser classe: React so oferece captura de erro de renderizacao por
 * componentDidCatch, que nao tem equivalente em hook.
 */
export class LimiteDeErro extends Component<{ children: ReactNode }, { falhou: boolean }> {
  state = { falhou: false };

  static getDerivedStateFromError() {
    return { falhou: true };
  }

  componentDidCatch(erro: Error, info: ErrorInfo) {
    // Console apenas: nada de enviar rastro de erro para fora, porque o
    // estado do componente pode conter dado clinico.
    console.error('Falha na interface:', erro.message, info.componentStack);
  }

  render() {
    if (!this.state.falhou) {
      return this.props.children;
    }

    return (
      <div className="state state-danger" style={{ minHeight: '100vh' }} role="alert">
        <p className="state-title">Algo saiu do esperado</p>
        <p className="state-text">
          A tela não pôde ser exibida. Seus dados não foram perdidos — recarregue a página para
          continuar.
        </p>
        <div className="row" style={{ justifyContent: 'center' }}>
          <button type="button" className="btn btn-primary" onClick={() => window.location.reload()}>
            Recarregar
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => {
              window.location.href = '/';
            }}
          >
            Voltar ao início
          </button>
        </div>
      </div>
    );
  }
}
