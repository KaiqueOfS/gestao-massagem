package com.terapia.api.faturamento;

import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.ClienteService;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.common.exception.RegraDeNegocioException;
import com.terapia.api.faturamento.dto.AtualizarPacoteRequest;
import com.terapia.api.faturamento.dto.CriarPacoteRequest;
import com.terapia.api.faturamento.dto.PacoteResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PacoteService {

    private final PacoteRepository pacoteRepository;
    private final ClienteService clienteService;

    public PacoteService(PacoteRepository pacoteRepository, ClienteService clienteService) {
        this.pacoteRepository = pacoteRepository;
        this.clienteService = clienteService;
    }

    @Transactional(readOnly = true)
    public List<PacoteResponse> listar(Boolean ativo) {
        return pacoteRepository.buscar(ativo).stream().map(PacoteResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<PacoteResponse> listarDoCliente(UUID clienteId) {
        return pacoteRepository.findDoCliente(clienteId).stream().map(PacoteResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PacoteResponse buscarPorId(UUID id) {
        return PacoteResponse.from(buscarEntidade(id));
    }

    /**
     * Um cliente so pode ter um pacote ativo por vez — e ele que os
     * lancamentos do tipo PACOTE consomem. O indice unico parcial no banco
     * garante isso mesmo sob requisicoes simultaneas; a checagem aqui existe
     * para dar a mensagem correta no caso normal.
     */
    @Transactional
    public PacoteResponse criar(CriarPacoteRequest req) {
        Cliente cliente = clienteService.buscarEntidade(req.clienteId());

        if (pacoteRepository.existsByClienteIdAndAtivoTrue(cliente.getId())) {
            throw new RegraDeNegocioException(
                    "Este cliente já tem um pacote ativo. Encerre o pacote atual antes de criar outro.");
        }

        Pacote pacote = new Pacote(cliente, req.totalSessoes(), req.valorTotal(),
                limpar(req.descricao()));
        return PacoteResponse.from(pacoteRepository.save(pacote));
    }

    @Transactional
    public PacoteResponse atualizar(UUID id, AtualizarPacoteRequest req) {
        Pacote pacote = buscarEntidade(id);
        pacote.atualizar(req.totalSessoes(), req.valorTotal(), limpar(req.descricao()));
        return PacoteResponse.from(pacote);
    }

    @Transactional
    public PacoteResponse encerrar(UUID id) {
        Pacote pacote = buscarEntidade(id);
        pacote.encerrar();
        return PacoteResponse.from(pacote);
    }

    /**
     * Pacote com sessoes ja consumidas nao e apagado: ele sustenta os
     * lancamentos que fazem parte do historico financeiro. Nesse caso a
     * operacao vira encerramento.
     */
    @Transactional
    public void excluir(UUID id) {
        Pacote pacote = buscarEntidade(id);
        if (pacote.getSessoesRealizadas() > 0) {
            throw new RegraDeNegocioException(
                    "Este pacote já tem sessões utilizadas e faz parte do histórico financeiro. "
                    + "Encerre o pacote em vez de exclui-lo.");
        }
        pacoteRepository.delete(pacote);
    }

    private Pacote buscarEntidade(UUID id) {
        return pacoteRepository.findByIdComCliente(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pacote não encontrado."));
    }

    private String limpar(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return t.isEmpty() ? null : t;
    }
}
