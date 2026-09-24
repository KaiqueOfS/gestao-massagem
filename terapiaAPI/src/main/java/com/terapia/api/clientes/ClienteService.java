package com.terapia.api.clientes;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.clientes.dto.AtualizarClienteRequest;
import com.terapia.api.clientes.dto.CadastrarClienteRequest;
import com.terapia.api.clientes.dto.ClienteResponse;
import com.terapia.api.clientes.dto.ClienteResumoResponse;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.common.exception.RegraDeNegocioException;
import com.terapia.api.faturamento.PacoteRepository;
import com.terapia.api.planos.PlanoTerapeuticoRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final PlanoTerapeuticoRepository planoRepository;
    private final PacoteRepository pacoteRepository;

    public ClienteService(ClienteRepository clienteRepository,
            AgendamentoRepository agendamentoRepository,
            PlanoTerapeuticoRepository planoRepository,
            PacoteRepository pacoteRepository) {
        this.clienteRepository = clienteRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.planoRepository = planoRepository;
        this.pacoteRepository = pacoteRepository;
    }

    @Transactional(readOnly = true)
    public List<ClienteResumoResponse> listar(String nome, Boolean ativo) {
        List<Cliente> clientes;
        if (nome != null && !nome.isBlank()) {
            clientes = clienteRepository.buscarPorNome(nome.trim(), ativo);
        } else if (ativo != null) {
            clientes = clienteRepository.findAllByAtivoOrderByNomeAsc(ativo);
        } else {
            clientes = clienteRepository.findAllByOrderByNomeAsc();
        }
        return clientes.stream().map(ClienteResumoResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(UUID id) {
        return ClienteResponse.from(buscarEntidade(id));
    }

    @Transactional(readOnly = true)
    public Cliente buscarEntidade(UUID id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Cliente não encontrado."));
    }

    @Transactional
    public ClienteResponse cadastrar(CadastrarClienteRequest req) {
        Cliente cliente = new Cliente(
                normalizar(req.nome()), req.dataNascimento(), normalizar(req.telefone()),
                normalizar(req.email()), req.sexo(), normalizar(req.profissao()),
                req.queixaPrincipal(), req.condicoesSaude(), req.medicamentos(),
                req.observacoes(), req.tipoAtendimento());
        return ClienteResponse.from(clienteRepository.save(cliente));
    }

    @Transactional
    public ClienteResponse atualizar(UUID id, AtualizarClienteRequest req) {
        Cliente cliente = buscarEntidade(id);

        // Checagem explicita antes de escrever: se a ficha avancou desde que
        // esta edicao comecou, recusa. O @Version da entidade ainda cobre o
        // caso raro de duas gravacoes passarem por aqui ao mesmo tempo — a
        // segunda falha no UPDATE e vira 409 pelo GlobalExceptionHandler.
        if (!req.versao().equals(cliente.getVersao())) {
            throw new RegraDeNegocioException(
                    "Este cadastro foi alterado por outra tela depois que você abriu esta edição. "
                    + "Recarregue a ficha para ver a versão atual e refaça a alteração — "
                    + "nada do que você digitou foi gravado por cima.");
        }

        cliente.atualizar(
                normalizar(req.nome()), req.dataNascimento(), normalizar(req.telefone()),
                normalizar(req.email()), req.sexo(), normalizar(req.profissao()),
                req.queixaPrincipal(), req.condicoesSaude(), req.medicamentos(),
                req.observacoes(), req.tipoAtendimento());

        // Flush antes de montar a resposta: o @Version so incrementa quando o
        // UPDATE vai ao banco. Sem isto a API devolveria a versao ANTIGA, e a
        // proxima gravacao da mesma tela levaria um 409 sem ninguem ter
        // editado nada em paralelo.
        clienteRepository.saveAndFlush(cliente);
        return ClienteResponse.from(cliente);
    }

    @Transactional
    public ClienteResponse alterarSituacao(UUID id, boolean ativo) {
        Cliente cliente = buscarEntidade(id);
        if (ativo) {
            cliente.reativar();
        } else {
            cliente.inativar();
        }
        return ClienteResponse.from(cliente);
    }

    /**
     * Exclusao fisica so e permitida enquanto o cliente nao tem historico
     * clinico nem financeiro. Historico e qualquer agendamento (e, por ele,
     * prontuario e lancamento), plano terapeutico ou pacote: apagar o cliente
     * perderia esse registro — nesse caso a operacao vira inativacao, que e
     * reversivel.
     *
     * Antes so agendamentos contavam: um cliente com plano ou pacote, mas sem
     * sessao, caia no DELETE e a chave estrangeira recusava com um 409
     * generico que nao dizia o que fazer.
     */
    @Transactional
    public ResultadoExclusao excluir(UUID id) {
        Cliente cliente = buscarEntidade(id);

        if (temHistorico(id)) {
            cliente.inativar();
            return ResultadoExclusao.INATIVADO;
        }
        clienteRepository.delete(cliente);
        return ResultadoExclusao.EXCLUIDO;
    }

    private boolean temHistorico(UUID clienteId) {
        return agendamentoRepository.existsByClienteId(clienteId)
                || planoRepository.existsByClienteId(clienteId)
                || pacoteRepository.existsByClienteId(clienteId);
    }

    public enum ResultadoExclusao { EXCLUIDO, INATIVADO }

    private String normalizar(String valor) {
        if (valor == null) {
            return null;
        }
        String limpo = valor.trim();
        return limpo.isEmpty() ? null : limpo;
    }
}
