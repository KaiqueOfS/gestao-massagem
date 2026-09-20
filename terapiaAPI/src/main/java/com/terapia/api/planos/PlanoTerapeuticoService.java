package com.terapia.api.planos;

import com.terapia.api.clientes.Cliente;
import com.terapia.api.clientes.ClienteService;
import com.terapia.api.common.exception.RecursoNaoEncontradoException;
import com.terapia.api.planos.dto.PlanoResponse;
import com.terapia.api.planos.dto.SalvarPlanoRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlanoTerapeuticoService {

    private final PlanoTerapeuticoRepository planoRepository;
    private final ClienteService clienteService;

    public PlanoTerapeuticoService(PlanoTerapeuticoRepository planoRepository,
            ClienteService clienteService) {
        this.planoRepository = planoRepository;
        this.clienteService = clienteService;
    }

    @Transactional(readOnly = true)
    public List<PlanoResponse> historicoDoCliente(UUID clienteId) {
        return planoRepository.findHistoricoDoCliente(clienteId).stream()
                .map(PlanoResponse::from).toList();
    }

    /** Plano vigente do cliente, ou vazio se ele ainda nao tem plano. */
    @Transactional(readOnly = true)
    public Optional<PlanoResponse> vigenteDoCliente(UUID clienteId) {
        return planoRepository.findVigente(clienteId, PageRequest.of(0, 1)).stream()
                .findFirst().map(PlanoResponse::from);
    }

    @Transactional(readOnly = true)
    public PlanoResponse buscarPorId(UUID id) {
        return PlanoResponse.from(buscarEntidade(id));
    }

    @Transactional
    public PlanoResponse criar(UUID clienteId, SalvarPlanoRequest req) {
        Cliente cliente = clienteService.buscarEntidade(clienteId);
        PlanoTerapeutico plano = new PlanoTerapeutico(cliente);
        aplicar(plano, req);
        return PlanoResponse.from(planoRepository.save(plano));
    }

    @Transactional
    public PlanoResponse atualizar(UUID id, SalvarPlanoRequest req) {
        PlanoTerapeutico plano = buscarEntidade(id);
        aplicar(plano, req);
        return PlanoResponse.from(plano);
    }

    @Transactional
    public void excluir(UUID id) {
        PlanoTerapeutico plano = planoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Plano terapêutico não encontrado."));
        planoRepository.delete(plano);
    }

    // -------------------------------------------------------------------------

    private PlanoTerapeutico buscarEntidade(UUID id) {
        return planoRepository.findByIdComCliente(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Plano terapêutico não encontrado."));
    }

    private void aplicar(PlanoTerapeutico plano, SalvarPlanoRequest req) {
        plano.preencher(
                req.queixaPrincipal().trim(), req.nivelDor(), limpar(req.frequenciaRecomendada()),
                limpar(req.terapiaIndicada()), limpar(req.metas()), limpar(req.planoTexto()),
                req.origem());
    }

    private String limpar(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return t.isEmpty() ? null : t;
    }
}
