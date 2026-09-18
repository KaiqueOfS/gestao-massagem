package com.terapia.api.clientes;

import com.terapia.api.clientes.dto.AlterarSituacaoRequest;
import com.terapia.api.clientes.dto.AtualizarClienteRequest;
import com.terapia.api.clientes.dto.CadastrarClienteRequest;
import com.terapia.api.clientes.dto.ClienteResponse;
import com.terapia.api.clientes.dto.ClienteResumoResponse;
import com.terapia.api.clientes.dto.ResultadoExclusaoResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

    private final ClienteService clienteService;

    public ClienteController(ClienteService clienteService) {
        this.clienteService = clienteService;
    }

    @GetMapping
    public List<ClienteResumoResponse> listar(@RequestParam(required = false) String nome,
            @RequestParam(required = false) Boolean ativo) {
        return clienteService.listar(nome, ativo);
    }

    @GetMapping("/{id}")
    public ClienteResponse buscarPorId(@PathVariable UUID id) {
        return clienteService.buscarPorId(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClienteResponse cadastrar(@Valid @RequestBody CadastrarClienteRequest req) {
        return clienteService.cadastrar(req);
    }

    @PutMapping("/{id}")
    public ClienteResponse atualizar(@PathVariable UUID id, @Valid @RequestBody AtualizarClienteRequest req) {
        return clienteService.atualizar(id, req);
    }

    @PatchMapping("/{id}/situacao")
    public ClienteResponse alterarSituacao(@PathVariable UUID id,
            @Valid @RequestBody AlterarSituacaoRequest req) {
        return clienteService.alterarSituacao(id, req.ativo());
    }

    /**
     * Cliente sem historico e removido de fato; com historico, e inativado —
     * a resposta diz qual das duas aconteceu para a interface dar o retorno
     * correto a terapeuta.
     */
    @DeleteMapping("/{id}")
    public ResultadoExclusaoResponse excluir(@PathVariable UUID id) {
        return ResultadoExclusaoResponse.de(clienteService.excluir(id));
    }
}
