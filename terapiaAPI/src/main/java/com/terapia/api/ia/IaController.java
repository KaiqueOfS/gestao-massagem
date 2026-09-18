package com.terapia.api.ia;

import com.terapia.api.ia.dto.StatusIaResponse;
import com.terapia.api.ia.dto.SugestaoPlanoRequest;
import com.terapia.api.ia.dto.SugestaoPlanoResponse;
import com.terapia.api.ia.dto.SugestaoResponse;
import com.terapia.api.ia.dto.SugestaoTecnicasRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de sugestao. Todos sao POST com corpo: dado clinico nunca viaja
 * em query string, onde acabaria em log de servidor e historico de navegador.
 *
 * Nenhum destes endpoints grava nada. Sugerir e mostrar texto na tela.
 */
@RestController
@RequestMapping("/api/ia")
public class IaController {

    private final IaService iaService;

    public IaController(IaService iaService) {
        this.iaService = iaService;
    }

    @GetMapping("/status")
    public StatusIaResponse status() {
        return iaService.status();
    }

    @PostMapping("/sugestoes/tecnicas")
    public SugestaoResponse sugerirTecnicas(@Valid @RequestBody SugestaoTecnicasRequest req) {
        return iaService.sugerirTecnicas(req);
    }

    @PostMapping("/sugestoes/plano")
    public SugestaoPlanoResponse sugerirPlano(@Valid @RequestBody SugestaoPlanoRequest req) {
        return iaService.sugerirPlano(req);
    }
}
