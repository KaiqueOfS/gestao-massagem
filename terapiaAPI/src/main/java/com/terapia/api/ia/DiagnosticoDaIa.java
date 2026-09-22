package com.terapia.api.ia;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Diz no log de inicializacao qual provedor de IA esta ativo e se ele tem
 * credencial — nunca o valor da credencial.
 *
 * Existe por causa de uma falha silenciosa real: o provedor padrao e
 * anthropic, entao subir o backend so com GROQ_API_KEY (sem IA_PROVEDOR=groq)
 * deixava a IA desligada. /api/ia/status respondia disponivel=false, a tela
 * escondia o assistente e nada no log apontava a causa. Configuracao errada
 * precisa aparecer onde quem sobe o sistema olha.
 */
@Component
public class DiagnosticoDaIa {

    private static final Logger log = LoggerFactory.getLogger(DiagnosticoDaIa.class);

    private final IAProvider provedor;
    private final String provedorConfigurado;
    private final boolean temChaveAnthropic;
    private final boolean temChaveGroq;

    public DiagnosticoDaIa(IAProvider provedor,
            @Value("${ia.provedor:anthropic}") String provedorConfigurado,
            @Value("${ia.api-key:}") String chaveAnthropic,
            @Value("${ia.groq.api-key:}") String chaveGroq) {
        this.provedor = provedor;
        this.provedorConfigurado = provedorConfigurado;
        this.temChaveAnthropic = chaveAnthropic != null && !chaveAnthropic.isBlank();
        this.temChaveGroq = chaveGroq != null && !chaveGroq.isBlank();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void registrar() {
        mensagens().forEach(m -> {
            if (m.alerta()) {
                log.warn(m.texto());
            } else {
                log.info(m.texto());
            }
        });
    }

    /** Separado do log para ser testavel sem capturar saida. */
    List<Mensagem> mensagens() {
        List<Mensagem> saida = new ArrayList<>();
        boolean configurado = provedor.configurado();

        saida.add(new Mensagem(!configurado, String.format(
                "Assistencia por IA: provedor=%s, modelo=%s, %s",
                provedorConfigurado, provedor.getModelo(),
                configurado ? "credencial presente" : "SEM credencial — modo manual")));

        if (!configurado && "anthropic".equalsIgnoreCase(provedorConfigurado) && temChaveGroq) {
            saida.add(new Mensagem(true,
                    "GROQ_API_KEY esta definida, mas IA_PROVEDOR nao e 'groq': a chave do Groq "
                    + "esta sendo ignorada. Defina IA_PROVEDOR=groq para usa-la."));
        }
        if (!configurado && "groq".equalsIgnoreCase(provedorConfigurado) && temChaveAnthropic) {
            saida.add(new Mensagem(true,
                    "ANTHROPIC_API_KEY esta definida, mas IA_PROVEDOR=groq e GROQ_API_KEY esta "
                    + "vazia: defina GROQ_API_KEY ou volte IA_PROVEDOR para 'anthropic'."));
        }
        return saida;
    }

    record Mensagem(boolean alerta, String texto) {}
}
