package com.terapia.api.agendamentos;

import com.terapia.api.agendamentos.dto.AgendamentoResponse;
import com.terapia.api.agendamentos.dto.AlterarStatusRequest;
import com.terapia.api.agendamentos.dto.AtualizarAgendamentoRequest;
import com.terapia.api.agendamentos.dto.CriarAgendamentoRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/agendamentos")
public class AgendamentoController {

    private final AgendamentoService agendamentoService;

    public AgendamentoController(AgendamentoService agendamentoService) {
        this.agendamentoService = agendamentoService;
    }

    /**
     * Vista diaria: inicio = fim = o dia. Vista mensal: inicio e fim do mes.
     * O parametro 'data' e um atalho para o dia unico.
     */
    @GetMapping
    public List<AgendamentoResponse> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) StatusAgendamento status,
            @RequestParam(required = false) UUID clienteId) {
        LocalDate de = data != null ? data : inicio;
        LocalDate ate = data != null ? data : fim;
        return agendamentoService.listar(de, ate, status, clienteId);
    }

    @GetMapping("/{id}")
    public AgendamentoResponse buscarPorId(@PathVariable UUID id) {
        return agendamentoService.buscarPorId(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AgendamentoResponse criar(@Valid @RequestBody CriarAgendamentoRequest req) {
        return agendamentoService.criar(req);
    }

    @PutMapping("/{id}")
    public AgendamentoResponse atualizar(@PathVariable UUID id,
            @Valid @RequestBody AtualizarAgendamentoRequest req) {
        return agendamentoService.atualizar(id, req);
    }

    @PatchMapping("/{id}/status")
    public AgendamentoResponse alterarStatus(@PathVariable UUID id,
            @Valid @RequestBody AlterarStatusRequest req) {
        return agendamentoService.alterarStatus(id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable UUID id) {
        agendamentoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
