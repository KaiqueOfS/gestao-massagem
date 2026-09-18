package com.terapia.api.prontuarios;

import com.terapia.api.prontuarios.dto.CriarProntuarioRequest;
import com.terapia.api.prontuarios.dto.ProntuarioResponse;
import com.terapia.api.prontuarios.dto.SalvarProntuarioRequest;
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
public class ProntuarioController {

    private final ProntuarioService prontuarioService;

    public ProntuarioController(ProntuarioService prontuarioService) {
        this.prontuarioService = prontuarioService;
    }

    @GetMapping("/prontuarios/{id}")
    public ProntuarioResponse buscarPorId(@PathVariable UUID id) {
        return prontuarioService.buscarPorId(id);
    }

    /** Prontuario de uma sessao: o id vai no caminho, nunca em query string. */
    @GetMapping("/agendamentos/{agendamentoId}/prontuario")
    public ProntuarioResponse buscarPorAgendamento(@PathVariable UUID agendamentoId) {
        return prontuarioService.buscarPorAgendamento(agendamentoId);
    }

    @GetMapping("/clientes/{clienteId}/prontuarios")
    public List<ProntuarioResponse> historicoDoCliente(@PathVariable UUID clienteId) {
        return prontuarioService.historicoDoCliente(clienteId);
    }

    @PostMapping("/prontuarios")
    @ResponseStatus(HttpStatus.CREATED)
    public ProntuarioResponse criar(@Valid @RequestBody CriarProntuarioRequest req) {
        return prontuarioService.criar(req);
    }

    @PutMapping("/prontuarios/{id}")
    public ProntuarioResponse atualizar(@PathVariable UUID id,
            @Valid @RequestBody SalvarProntuarioRequest dados) {
        return prontuarioService.atualizar(id, dados);
    }

    @DeleteMapping("/prontuarios/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id) {
        prontuarioService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
