package com.terapia.api.demo;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * O frontend usa rotas do navegador (/agenda, /clientes/123...). Recarregar a
 * pagina em uma delas pede esse caminho ao servidor, que nao tem arquivo com
 * esse nome: devolve o index.html e o React Router resolve a rota.
 *
 * Caminhos com ponto (arquivos como /assets/app.js) nao entram aqui, e nada sob
 * /api: um endpoint de API inexistente continua dando erro, e nao uma pagina.
 */
@Controller
@Profile("demo")
public class DemoSpaController {

    @GetMapping({
        "/{caminho:(?!api$)[^.]*}",
        "/{caminho:(?!api$)[^.]*}/{subcaminho:[^.]*}"
    })
    public String paginaInicial() {
        return "forward:/index.html";
    }
}
