package com.terapia.api.clientes;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.clientes.dto.AtualizarClienteRequest;
import com.terapia.api.clientes.dto.CadastrarClienteRequest;
import com.terapia.api.clientes.dto.ClienteResponse;
import com.terapia.api.clientes.dto.ClienteResumoResponse;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClienteService {

    private final ClienteRepository clienteRepository;
    private final AgendamentoRepository agendamentoRepository;

    public ClienteService(ClienteRepository clienteRepository,
            AgendamentoRepository agendamentoRepository) {
        this.clienteRepository = clienteRepository;
        this.agendamentoRepository = agendamentoRepository;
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
        cliente.atualizar(
                normalizar(req.nome()), req.dataNascimento(), normalizar(req.telefone()),
                normalizar(req.email()), req.sexo(), normalizar(req.profissao()),
                req.queixaPrincipal(), req.condicoesSaude(), req.medicamentos(),
                req.observacoes(), req.tipoAtendimento());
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
     * clinico nem financeiro. Com qualquer agendamento registrado, apagar
     * significaria perder prontuario e lancamentos por cascata — nesse caso
     * a operacao vira inativacao, que e reversivel.
     */
    @Transactional
    public ResultadoExclusao excluir(UUID id) {
        Cliente cliente = buscarEntidade(id);

        if (agendamentoRepository.existsByClienteId(id)) {
            cliente.inativar();
            return ResultadoExclusao.INATIVADO;
        }
        clienteRepository.delete(cliente);
        return ResultadoExclusao.EXCLUIDO;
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
