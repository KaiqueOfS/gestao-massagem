package com.terapia.api.faturamento;

import com.terapia.api.faturamento.dto.AlterarStatusLancamentoRequest;
import com.terapia.api.faturamento.dto.AtualizarLancamentoRequest;
import com.terapia.api.faturamento.dto.AtualizarPacoteRequest;
import com.terapia.api.faturamento.dto.CriarLancamentoRequest;
import com.terapia.api.faturamento.dto.CriarPacoteRequest;
import com.terapia.api.faturamento.dto.LancamentoResponse;
import com.terapia.api.faturamento.dto.PacoteResponse;
import com.terapia.api.faturamento.dto.ResumoFinanceiroResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.YearMonth;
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
@RequestMapping("/api")
public class FaturamentoController {

    private final LancamentoService lancamentoService;
    private final PacoteService pacoteService;

    public FaturamentoController(LancamentoService lancamentoService, PacoteService pacoteService) {
        this.lancamentoService = lancamentoService;
        this.pacoteService = pacoteService;
    }

    // --- Resumo -------------------------------------------------------------

    /** Visao geral do mes. Sem parametro, o mes corrente. */
    @GetMapping("/faturamento/resumo")
    public ResumoFinanceiroResponse resumo(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes) {
        return lancamentoService.resumoMensal(mes != null ? mes : YearMonth.now());
    }

    // --- Lancamentos --------------------------------------------------------

    @GetMapping("/lancamentos")
    public List<LancamentoResponse> listarLancamentos(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) StatusLancamento status,
            @RequestParam(required = false) UUID clienteId) {
        LocalDate de = mes != null ? mes.atDay(1) : inicio;
        LocalDate ate = mes != null ? mes.atEndOfMonth() : fim;
        return lancamentoService.listar(de, ate, status, clienteId);
    }

    @GetMapping("/lancamentos/{id}")
    public LancamentoResponse buscarLancamento(@PathVariable UUID id) {
        return lancamentoService.buscarPorId(id);
    }

    @PostMapping("/lancamentos")
    @ResponseStatus(HttpStatus.CREATED)
    public LancamentoResponse criarLancamento(@Valid @RequestBody CriarLancamentoRequest req) {
        return lancamentoService.criar(req);
    }

    @PutMapping("/lancamentos/{id}")
    public LancamentoResponse atualizarLancamento(@PathVariable UUID id,
            @Valid @RequestBody AtualizarLancamentoRequest req) {
        return lancamentoService.atualizar(id, req);
    }

    @PatchMapping("/lancamentos/{id}/status")
    public LancamentoResponse alterarStatusLancamento(@PathVariable UUID id,
            @Valid @RequestBody AlterarStatusLancamentoRequest req) {
        return lancamentoService.alterarStatus(id, req.status());
    }

    @DeleteMapping("/lancamentos/{id}")
    public ResponseEntity<Void> excluirLancamento(@PathVariable UUID id) {
        lancamentoService.excluir(id);
        return ResponseEntity.noContent().build();
    }

    // --- Pacotes ------------------------------------------------------------

    @GetMapping("/pacotes")
    public List<PacoteResponse> listarPacotes(@RequestParam(required = false) Boolean ativo) {
        return pacoteService.listar(ativo);
    }

    @GetMapping("/clientes/{clienteId}/pacotes")
    public List<PacoteResponse> pacotesDoCliente(@PathVariable UUID clienteId) {
        return pacoteService.listarDoCliente(clienteId);
    }

    @GetMapping("/pacotes/{id}")
    public PacoteResponse buscarPacote(@PathVariable UUID id) {
        return pacoteService.buscarPorId(id);
    }

    @PostMapping("/pacotes")
    @ResponseStatus(HttpStatus.CREATED)
    public PacoteResponse criarPacote(@Valid @RequestBody CriarPacoteRequest req) {
        return pacoteService.criar(req);
    }

    @PutMapping("/pacotes/{id}")
    public PacoteResponse atualizarPacote(@PathVariable UUID id,
            @Valid @RequestBody AtualizarPacoteRequest req) {
        return pacoteService.atualizar(id, req);
    }

    @PatchMapping("/pacotes/{id}/encerrar")
    public PacoteResponse encerrarPacote(@PathVariable UUID id) {
        return pacoteService.encerrar(id);
    }

    @DeleteMapping("/pacotes/{id}")
    public ResponseEntity<Void> excluirPacote(@PathVariable UUID id) {
        pacoteService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
