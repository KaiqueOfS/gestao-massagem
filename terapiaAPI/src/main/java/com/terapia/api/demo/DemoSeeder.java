package com.terapia.api.demo;

import com.terapia.api.agendamentos.AgendamentoService;
import com.terapia.api.agendamentos.StatusAgendamento;
import com.terapia.api.agendamentos.dto.AlterarStatusRequest;
import com.terapia.api.agendamentos.dto.CriarAgendamentoRequest;
import com.terapia.api.clientes.ClienteService;
import com.terapia.api.clientes.Sexo;
import com.terapia.api.clientes.TipoAtendimento;
import com.terapia.api.clientes.dto.CadastrarClienteRequest;
import com.terapia.api.faturamento.FormaPagamento;
import com.terapia.api.faturamento.LancamentoService;
import com.terapia.api.faturamento.PacoteService;
import com.terapia.api.faturamento.StatusLancamento;
import com.terapia.api.faturamento.TipoLancamento;
import com.terapia.api.faturamento.dto.CriarLancamentoRequest;
import com.terapia.api.faturamento.dto.CriarPacoteRequest;
import com.terapia.api.planos.OrigemPlano;
import com.terapia.api.planos.PlanoTerapeuticoService;
import com.terapia.api.planos.dto.SalvarPlanoRequest;
import com.terapia.api.prontuarios.ProntuarioService;
import com.terapia.api.prontuarios.dto.CriarProntuarioRequest;
import com.terapia.api.prontuarios.dto.SalvarProntuarioRequest;
import com.terapia.api.usuario.Usuario;
import com.terapia.api.usuario.UsuarioRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cria a conta demo e uma agenda de exemplo no perfil demo.
 *
 * Tudo aqui e FICTICIO: nomes inventados, e-mails em example.com (dominio
 * reservado pela IANA para documentacao), telefones 90000-xxxx, que nao existem,
 * e textos clinicos genericos. Nunca coloque neste arquivo dado de pessoa real.
 *
 * Passa pelos mesmos services que a API usa, entao as regras de negocio valem
 * tambem para os dados de exemplo (conflito de horario, sessao concluida antes
 * do prontuario, pacote consumido por lancamento...). As datas sao relativas a
 * hoje: a agenda e o dashboard sempre tem o que mostrar, em qualquer dia.
 *
 * A senha vem de DEMO_PASSWORD (app.demo.senha) e nunca e escrita em log.
 * Se algo falhar, a aplicacao nao sobe: uma demo sem conta ou sem dados e
 * pior do que um deploy que avisa na hora.
 */
@Component
@Profile("demo")
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private static final String MARCA = "[Dado fictício] ";

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final ClienteService clienteService;
    private final AgendamentoService agendamentoService;
    private final ProntuarioService prontuarioService;
    private final PlanoTerapeuticoService planoService;
    private final PacoteService pacoteService;
    private final LancamentoService lancamentoService;
    private final String nome;
    private final String email;
    private final String senha;

    public DemoSeeder(UsuarioRepository usuarios,
            PasswordEncoder passwordEncoder,
            ClienteService clienteService,
            AgendamentoService agendamentoService,
            ProntuarioService prontuarioService,
            PlanoTerapeuticoService planoService,
            PacoteService pacoteService,
            LancamentoService lancamentoService,
            @Value("${app.demo.nome}") String nome,
            @Value("${app.demo.email}") String email,
            @Value("${app.demo.senha}") String senha) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.clienteService = clienteService;
        this.agendamentoService = agendamentoService;
        this.prontuarioService = prontuarioService;
        this.planoService = planoService;
        this.pacoteService = pacoteService;
        this.lancamentoService = lancamentoService;
        this.nome = nome;
        this.email = email;
        this.senha = senha;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.findByEmail(email).isPresent()) {
            log.info("Conta demo ({}) ja existe; dados de exemplo mantidos.", email);
            return;
        }

        usuarios.save(new Usuario(nome, email, passwordEncoder.encode(senha)));

        LocalDate hoje = LocalDate.now();
        Map<String, UUID> clientes = criarClientes();
        criarPacotes(clientes);
        criarSessoesPassadas(clientes, hoje);
        criarSessoesAgendadas(clientes, hoje);
        criarPlanos(clientes);

        // Hugo ja tem historico (uma sessao concluida); inativar e o que o
        // sistema faz com cliente que deixou de ser atendido.
        clienteService.alterarSituacao(clientes.get("Hugo"), false);

        log.info("Conta demo criada ({}) com {} clientes de exemplo.", email, clientes.size());
    }

    // -------------------------------------------------------------------------
    // Clientes
    // -------------------------------------------------------------------------

    private record ClienteSeed(String nome, LocalDate nascimento, Sexo sexo, String profissao,
            String queixa, TipoAtendimento tipo) {

        String chave() {
            return nome.substring(0, nome.indexOf(' '));
        }
    }

    private Map<String, UUID> criarClientes() {
        List<ClienteSeed> seeds = List.of(
                new ClienteSeed("Ana Exemplo", LocalDate.of(1990, 3, 14), Sexo.FEMININO, "Designer",
                        "Tensão na região cervical e nos ombros após longas horas no computador.",
                        TipoAtendimento.AVULSO),
                new ClienteSeed("Bruno Teste", LocalDate.of(1985, 7, 2), Sexo.MASCULINO, "Professor",
                        "Dor lombar recorrente, mais forte no fim do dia.", TipoAtendimento.AVULSO),
                new ClienteSeed("Carla Demonstração", LocalDate.of(1978, 11, 23), Sexo.FEMININO,
                        "Contadora", "Estresse e dificuldade para relaxar.", TipoAtendimento.PACOTE),
                new ClienteSeed("Daniel Fictício", LocalDate.of(1993, 1, 30), Sexo.MASCULINO,
                        "Corredor amador", "Rigidez nas panturrilhas depois dos treinos.",
                        TipoAtendimento.PACOTE),
                new ClienteSeed("Elisa Modelo", LocalDate.of(1969, 5, 9), Sexo.FEMININO, "Aposentada",
                        "Sensação de peso e inchaço nas pernas.", TipoAtendimento.AVULSO),
                new ClienteSeed("Fábio Amostra", LocalDate.of(1982, 9, 17), Sexo.MASCULINO,
                        "Motorista", "Dor entre as escápulas.", TipoAtendimento.AVULSO),
                new ClienteSeed("Gabriela Ilustrativa", LocalDate.of(1996, 12, 5), Sexo.FEMININO,
                        "Estudante", "Tensão no pescoço em época de provas.", TipoAtendimento.AVULSO),
                new ClienteSeed("Hugo Simulado", LocalDate.of(1975, 4, 21), Sexo.MASCULINO,
                        "Engenheiro", "Rigidez nas costas.", TipoAtendimento.AVULSO));

        Map<String, UUID> ids = new LinkedHashMap<>();
        int numero = 1;
        for (ClienteSeed seed : seeds) {
            String sufixo = "%04d".formatted(numero++);
            var criado = clienteService.cadastrar(new CadastrarClienteRequest(
                    seed.nome(),
                    seed.nascimento(),
                    "(11) 90000-" + sufixo,
                    "contato" + sufixo + "@example.com",
                    seed.sexo(),
                    seed.profissao(),
                    seed.queixa(),
                    "Nenhuma condição informada.",
                    "Nenhum medicamento informado.",
                    MARCA + "Cliente de exemplo da demonstração.",
                    seed.tipo()));
            ids.put(seed.chave(), criado.id());
        }
        return ids;
    }

    // -------------------------------------------------------------------------
    // Pacotes
    // -------------------------------------------------------------------------

    private void criarPacotes(Map<String, UUID> clientes) {
        pacoteService.criar(new CriarPacoteRequest(clientes.get("Carla"), 5,
                new BigDecimal("600.00"), "Pacote de 5 sessões de Massagem Relaxante"));
        pacoteService.criar(new CriarPacoteRequest(clientes.get("Daniel"), 4,
                new BigDecimal("520.00"), "Pacote de 4 sessões de Massagem Desportiva"));
    }

    // -------------------------------------------------------------------------
    // Sessoes
    // -------------------------------------------------------------------------

    private record Cobranca(String valor, FormaPagamento forma, StatusLancamento status,
            TipoLancamento tipo) {
    }

    private record SessaoPassada(String cliente, int diasAtras, LocalTime hora, int duracao,
            String terapia, boolean comProntuario, Cobranca cobranca) {
    }

    /**
     * Em ordem cronologica: a posicao das sessoes dentro de um pacote e a ordem
     * em que os lancamentos sao criados. Todas em dias anteriores a hoje, entao
     * "concluir" nunca esbarra na regra de so concluir depois do inicio.
     *
     * Duas ficam de proposito com pendencia, para o dashboard mostrar algo real:
     * uma sem prontuario e uma com pagamento pendente.
     */
    private void criarSessoesPassadas(Map<String, UUID> clientes, LocalDate hoje) {
        List<SessaoPassada> sessoes = List.of(
                new SessaoPassada("Hugo", 45, LocalTime.of(11, 0), 60, "Shiatsu", true,
                        avulso("170.00", FormaPagamento.CARTAO, StatusLancamento.PAGO)),
                new SessaoPassada("Ana", 35, LocalTime.of(10, 0), 60, "Massagem Relaxante", true,
                        avulso("160.00", FormaPagamento.PIX, StatusLancamento.PAGO)),
                new SessaoPassada("Bruno", 28, LocalTime.of(14, 0), 60, "Liberação Miofascial", true,
                        avulso("180.00", FormaPagamento.CARTAO, StatusLancamento.PAGO)),
                new SessaoPassada("Carla", 21, LocalTime.of(9, 0), 60, "Massagem Relaxante", true,
                        pacote("120.00", StatusLancamento.PAGO)),
                new SessaoPassada("Carla", 14, LocalTime.of(9, 0), 60, "Massagem Relaxante", true,
                        pacote("120.00", StatusLancamento.PAGO)),
                new SessaoPassada("Daniel", 10, LocalTime.of(16, 0), 90, "Massagem Desportiva", true,
                        pacote("130.00", StatusLancamento.PAGO)),
                new SessaoPassada("Elisa", 7, LocalTime.of(11, 0), 60, "Drenagem Linfática", true,
                        avulso("150.00", FormaPagamento.DINHEIRO, StatusLancamento.PENDENTE)),
                new SessaoPassada("Ana", 4, LocalTime.of(15, 0), 60, "Massagem Relaxante", true,
                        avulso("160.00", FormaPagamento.PIX, StatusLancamento.PAGO)),
                new SessaoPassada("Fábio", 2, LocalTime.of(10, 0), 60, "Liberação Miofascial", false,
                        avulso("180.00", FormaPagamento.PIX, StatusLancamento.PENDENTE)),
                new SessaoPassada("Carla", 1, LocalTime.of(17, 0), 60, "Massagem Relaxante", true,
                        pacote("120.00", StatusLancamento.PAGO)));

        for (SessaoPassada s : sessoes) {
            UUID agendamentoId = agendar(clientes.get(s.cliente()), hoje.minusDays(s.diasAtras()),
                    s.hora(), s.duracao(), s.terapia());
            agendamentoService.alterarStatus(agendamentoId,
                    new AlterarStatusRequest(StatusAgendamento.CONCLUIDO));

            if (s.comProntuario()) {
                prontuarioService.criar(new CriarProntuarioRequest(agendamentoId,
                        prontuario(s.terapia(), s.duracao())));
            }
            lancamentoService.criar(new CriarLancamentoRequest(agendamentoId,
                    new BigDecimal(s.cobranca().valor()), s.cobranca().forma(),
                    s.cobranca().tipo(), s.cobranca().status()));
        }

        // Uma sessao cancelada, para o historico mostrar os dois desfechos.
        UUID cancelada = agendar(clientes.get("Gabriela"), hoje.minusDays(3), LocalTime.of(9, 0), 60,
                "Shiatsu");
        agendamentoService.alterarStatus(cancelada,
                new AlterarStatusRequest(StatusAgendamento.CANCELADO));
    }

    private record SessaoAgendada(String cliente, LocalDate data, LocalTime hora, int duracao,
            String terapia) {
    }

    private void criarSessoesAgendadas(Map<String, UUID> clientes, LocalDate hoje) {
        // Hoje: duas sessoes por vir (ou, tarde da noite, nos ultimos horarios do dia).
        LocalTime primeira = primeiroHorarioDeHoje(LocalTime.now());
        LocalTime segunda = primeira.plusMinutes(90);

        List<SessaoAgendada> sessoes = List.of(
                new SessaoAgendada("Bruno", hoje, primeira, 60, "Liberação Miofascial"),
                new SessaoAgendada("Elisa", hoje, segunda, 60, "Drenagem Linfática"),
                new SessaoAgendada("Carla", hoje.plusDays(1), LocalTime.of(10, 0), 60, "Massagem Relaxante"),
                new SessaoAgendada("Ana", hoje.plusDays(2), LocalTime.of(15, 0), 60, "Massagem Relaxante"),
                new SessaoAgendada("Daniel", hoje.plusDays(3), LocalTime.of(9, 0), 90, "Massagem Desportiva"),
                new SessaoAgendada("Fábio", hoje.plusDays(5), LocalTime.of(14, 0), 60, "Liberação Miofascial"),
                new SessaoAgendada("Gabriela", hoje.plusDays(8), LocalTime.of(11, 0), 60, "Shiatsu"),
                new SessaoAgendada("Elisa", hoje.plusDays(12), LocalTime.of(16, 0), 60, "Drenagem Linfática"));

        for (SessaoAgendada s : sessoes) {
            agendar(clientes.get(s.cliente()), s.data(), s.hora(), s.duracao(), s.terapia());
        }
    }

    /**
     * Uma hora a frente do "agora", em meia hora cheia, entre 07:00 e 20:00. O teto
     * garante que a segunda sessao do dia (90 min depois, 60 de duracao) termine
     * antes da meia-noite e que as duas nunca se sobreponham.
     */
    static LocalTime primeiroHorarioDeHoje(LocalTime agora) {
        int minutos = agora.getHour() * 60 + agora.getMinute() + 60;
        int emMeiaHora = ((minutos + 29) / 30) * 30;
        int limitado = Math.max(7 * 60, Math.min(emMeiaHora, 20 * 60));
        return LocalTime.of(limitado / 60, limitado % 60);
    }

    private UUID agendar(UUID clienteId, LocalDate data, LocalTime hora, int duracao, String terapia) {
        return agendamentoService.criar(
                new CriarAgendamentoRequest(clienteId, data, hora, duracao, terapia)).id();
    }

    // -------------------------------------------------------------------------
    // Planos terapeuticos
    // -------------------------------------------------------------------------

    private void criarPlanos(Map<String, UUID> clientes) {
        planoService.criar(clientes.get("Ana"), new SalvarPlanoRequest(
                "Tensão cervical e nos ombros por muitas horas sentada.", 6,
                "1 vez por semana, por 4 semanas", "Massagem Relaxante",
                "Reduzir a dor de 6 para 3 em 4 semanas.",
                MARCA + "Sessões semanais com foco em cervical e trapézio, mais pausas ativas "
                        + "durante o trabalho.",
                OrigemPlano.MANUAL));
        planoService.criar(clientes.get("Bruno"), new SalvarPlanoRequest(
                "Dor lombar recorrente, pior ao fim do dia.", 7,
                "A cada 15 dias", "Liberação Miofascial",
                "Diminuir os episódios de dor lombar e melhorar a mobilidade.",
                MARCA + "Liberação da região lombar e glútea, com orientação de alongamentos "
                        + "para fazer em casa.",
                OrigemPlano.MANUAL));
        planoService.criar(clientes.get("Carla"), new SalvarPlanoRequest(
                "Estresse e dificuldade para relaxar.", 4,
                "1 vez por semana", "Massagem Relaxante",
                "Melhorar a qualidade do sono e a sensação de relaxamento.",
                MARCA + "Pacote de 5 sessões de massagem relaxante, com reavaliação ao final.",
                OrigemPlano.MANUAL));
    }

    // -------------------------------------------------------------------------
    // Texto clinico de exemplo
    // -------------------------------------------------------------------------

    private record Tecnica(String tecnicas, String musculos, String materiais) {
    }

    private static final Map<String, Tecnica> TECNICAS = Map.of(
            "Massagem Relaxante", new Tecnica(
                    "Deslizamento suave, amassamento e pressão sustentada.",
                    "Trapézio, paravertebrais e deltoides.",
                    "Óleo de amêndoas e toalhas aquecidas."),
            "Liberação Miofascial", new Tecnica(
                    "Compressão isquêmica e liberação de pontos-gatilho.",
                    "Quadrado lombar, glúteos e piriforme.",
                    "Óleo neutro e bolas de liberação."),
            "Drenagem Linfática", new Tecnica(
                    "Bombeamento e deslizamento linfático em ritmo lento.",
                    "Membros inferiores.",
                    "Creme neutro e toalhas."),
            "Massagem Desportiva", new Tecnica(
                    "Fricção profunda e alongamentos passivos.",
                    "Gastrocnêmio, sóleo e isquiotibiais.",
                    "Óleo de arnica e faixas elásticas."),
            "Shiatsu", new Tecnica(
                    "Pressão com os polegares ao longo dos meridianos.",
                    "Costas e pescoço.",
                    "Colchonete e toalhas."));

    private static SalvarProntuarioRequest prontuario(String terapia, int duracao) {
        Tecnica t = TECNICAS.get(terapia);
        return new SalvarProntuarioRequest(
                "Relata desconforto na região tratada, em torno de 6 de 10.",
                terapia,
                t.tecnicas(),
                t.musculos(),
                t.materiais(),
                "Dor 6/10 antes da sessão.",
                "Dor 3/10 ao final, com sensação de alívio.",
                MARCA + "Sessão tranquila, boa resposta ao toque.",
                "Repetir a abordagem e reavaliar a dor na próxima sessão.",
                duracao);
    }

    private static Cobranca avulso(String valor, FormaPagamento forma, StatusLancamento status) {
        return new Cobranca(valor, forma, status, TipoLancamento.AVULSO);
    }

    /** Sessao de pacote: o valor e o de cada sessao, e a forma de pagamento ja foi acertada. */
    private static Cobranca pacote(String valor, StatusLancamento status) {
        return new Cobranca(valor, FormaPagamento.PIX, status, TipoLancamento.PACOTE);
    }
}
