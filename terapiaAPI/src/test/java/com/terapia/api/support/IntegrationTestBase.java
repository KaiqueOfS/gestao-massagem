package com.terapia.api.support;

import com.terapia.api.agendamentos.AgendamentoRepository;
import com.terapia.api.auth.entity.RefreshTokenRepository;
import com.terapia.api.clientes.ClienteRepository;
import com.terapia.api.faturamento.LancamentoRepository;
import com.terapia.api.faturamento.PacoteRepository;
import com.terapia.api.planos.PlanoTerapeuticoRepository;
import com.terapia.api.prontuarios.ProntuarioRepository;
import com.terapia.api.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * Base dos testes de integracao.
 *
 * Os testes rodam contra o banco terapia_test — um banco separado no mesmo
 * container do docker compose, criado por docker/initdb/01-create-test-db.sql.
 * Nunca contra o banco de desenvolvimento: as suites limpam tabelas entre
 * casos e apontar isso para o banco real apagaria dados de trabalho.
 *
 * Postgres de verdade, e nao H2, porque as migrations usam gen_random_uuid(),
 * indice unico parcial e CHECK compostos — comportamento que so o Postgres
 * reproduz fielmente.
 *
 * Testcontainers foi avaliado e descartado: o docker-java embarcado na versao
 * atual nao negocia a API do Docker Desktop 29.x no Windows (HTTP 400 em
 * /info). O banco dedicado resolve o mesmo problema sem essa dependencia.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
public abstract class IntegrationTestBase {

    @Autowired private LancamentoRepository lancamentoRepositoryBase;
    @Autowired private ProntuarioRepository prontuarioRepositoryBase;
    @Autowired private PacoteRepository pacoteRepositoryBase;
    @Autowired private PlanoTerapeuticoRepository planoRepositoryBase;
    @Autowired private AgendamentoRepository agendamentoRepositoryBase;
    @Autowired private ClienteRepository clienteRepositoryBase;
    @Autowired private RefreshTokenRepository refreshTokenRepositoryBase;
    @Autowired private UsuarioRepository usuarioRepositoryBase;

    /**
     * Limpeza centralizada, na ordem das chaves estrangeiras. Fica aqui para
     * que nenhuma suite precise lembrar da ordem correta nem herde sujeira de
     * outra classe de teste. O @BeforeEach da superclasse roda antes do da
     * subclasse, entao o cenario de cada teste e montado sobre base vazia.
     */
    @BeforeEach
    void limparBase() {
        lancamentoRepositoryBase.deleteAll();
        prontuarioRepositoryBase.deleteAll();
        pacoteRepositoryBase.deleteAll();
        planoRepositoryBase.deleteAll();
        agendamentoRepositoryBase.deleteAll();
        clienteRepositoryBase.deleteAll();
        refreshTokenRepositoryBase.deleteAll();
        usuarioRepositoryBase.deleteAll();
    }
}
