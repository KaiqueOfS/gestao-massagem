package com.terapia.api.planos;

import com.terapia.api.planos.dto.PlanoResponse;
import com.terapia.api.planos.dto.SalvarPlanoRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PlanoTerapeuticoController {

    private final PlanoTerapeuticoService planoService;

    public PlanoTerapeuticoController(PlanoTerapeuticoService planoService) {
        this.planoService = planoService;
    }

    @GetMapping("/clientes/{clienteId}/planos")
    public List<PlanoResponse> historico(@PathVariable UUID clienteId) {
        return planoService.historicoDoCliente(clienteId);
    }

    /**
     * Plano vigente. Cliente sem plano ainda nao e erro — e o estado inicial
     * normal, entao a resposta e 204 e a interface mostra o estado vazio.
     */
    @GetMapping("/clientes/{clienteId}/planos/vigente")
    public ResponseEntity<PlanoResponse> vigente(@PathVariable UUID clienteId) {
        return planoService.vigenteDoCliente(clienteId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/clientes/{clienteId}/planos")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanoResponse criar(@PathVariable UUID clienteId, @Valid @RequestBody SalvarPlanoRequest req) {
        return planoService.criar(clienteId, req);
    }

    @GetMapping("/planos/{id}")
    public PlanoResponse buscarPorId(@PathVariable UUID id) {
        return planoService.buscarPorId(id);
    }

    @PutMapping("/planos/{id}")
    public PlanoResponse atualizar(@PathVariable UUID id, @Valid @RequestBody SalvarPlanoRequest req) {
        return planoService.atualizar(id, req);
    }

    @DeleteMapping("/planos/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id) {
        planoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
