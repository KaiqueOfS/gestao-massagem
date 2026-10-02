package com.terapia.api.common.exception;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String MSG_INTEGRIDADE_GENERICA =
            "Não foi possível completar a operação: ela conflita com um dado já existente.";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<ErrorResponse> handleNaoEncontrado(RecursoNaoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(404, "RECURSO_NAO_ENCONTRADO", ex.getMessage()));
    }

    @ExceptionHandler(CredenciaisInvalidasException.class)
    public ResponseEntity<ErrorResponse> handleCredenciaisInvalidas(CredenciaisInvalidasException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, "CREDENCIAIS_INVALIDAS", ex.getMessage()));
    }

    @ExceptionHandler(MuitasTentativasException.class)
    public ResponseEntity<ErrorResponse> handleMuitasTentativas(MuitasTentativasException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ErrorResponse.of(429, "MUITAS_TENTATIVAS", ex.getMessage()));
    }

    @ExceptionHandler(RegraDeNegocioException.class)
    public ResponseEntity<ErrorResponse> handleRegraDeNegocio(RegraDeNegocioException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "REGRA_DE_NEGOCIO_VIOLADA", ex.getMessage()));
    }

    @ExceptionHandler(OperacaoInvalidaException.class)
    public ResponseEntity<ErrorResponse> handleOperacaoInvalida(OperacaoInvalidaException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.of(422, "OPERACAO_INVALIDA", ex.getMessage()));
    }

    /**
     * Indices unicos e FKs no banco sao a rede de seguranca contra condicoes de
     * corrida (ex: dois lancamentos para o mesmo agendamento). O service valida
     * antes, mas se dois requests concorrentes passarem, o banco rejeita com
     * DataIntegrityViolationException — sem este handler cairia em 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegridadeDados(DataIntegrityViolationException ex) {
        // So o NOME da restricao vai para o log: a mensagem completa do driver traz
        // os valores da linha (datas, horarios), que nao precisam estar em log.
        String restricao = nomeDaRestricao(ex);
        log.info("Violacao de integridade do banco (restricao: {})", restricao);
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "REGRA_DE_NEGOCIO_VIOLADA", mensagemDaRestricao(restricao)));
    }

    /**
     * Perdedor de uma corrida: a checagem do servico passou para as duas
     * requisicoes e o banco barrou a segunda. A mensagem tem de dizer o que
     * aconteceu, nao "conflita com um dado ja existente".
     */
    static String mensagemDaRestricao(String restricao) {
        if (restricao == null) {
            return MSG_INTEGRIDADE_GENERICA;
        }
        return switch (restricao) {
            case "ex_agendamentos_sem_sobreposicao", "uq_agendamentos_horario_ocupado" ->
                    "Conflito de horário: outra sessão passou a ocupar esse horário. "
                    + "Atualize a agenda e escolha outro horário.";
            case "uq_lancamentos_agendamento" ->
                    "Esta sessão já tem um lançamento financeiro registrado.";
            case "uq_pacotes_cliente_ativo" ->
                    "Este cliente já tem um pacote ativo. Encerre o pacote atual antes de criar outro.";
            case "uq_prontuarios_agendamento" ->
                    "Esta sessão já possui um prontuário registrado.";
            default -> MSG_INTEGRIDADE_GENERICA;
        };
    }

    private static final List<String> RESTRICOES_CONHECIDAS = List.of(
            "ex_agendamentos_sem_sobreposicao", "uq_agendamentos_horario_ocupado",
            "uq_lancamentos_agendamento", "uq_pacotes_cliente_ativo", "uq_prontuarios_agendamento");

    /**
     * O Hibernate informa o nome da restricao quando o driver o entrega; quando
     * nao (caso da restricao de exclusao em algumas versoes), o nome aparece
     * na mensagem da causa. So os nomes conhecidos sao procurados: a mensagem
     * em si, que traz valores da linha, nunca e repassada nem logada.
     */
    private static String nomeDaRestricao(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve
                    && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
            if (t.getCause() == t) {
                break;
            }
        }
        Throwable causa = org.springframework.core.NestedExceptionUtils.getMostSpecificCause(ex);
        String mensagem = causa.getMessage();
        if (mensagem != null) {
            for (String restricao : RESTRICOES_CONHECIDAS) {
                if (mensagem.contains(restricao)) {
                    return restricao;
                }
            }
        }
        return null;
    }

    /**
     * Deadlock ou timeout de lock: duas escritas conflitantes ao mesmo tempo,
     * e o banco abortou uma. Nao e erro do servidor — e o mesmo conflito que o
     * usuario veria se tivesse chegado segundos depois. Nada foi gravado por
     * esta requisicao; tentar de novo e seguro.
     */
    @ExceptionHandler(org.springframework.dao.PessimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleConflitoDeConcorrencia(
            org.springframework.dao.PessimisticLockingFailureException ex) {
        log.info("Conflito de concorrencia resolvido pelo banco ({})", ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "REGRA_DE_NEGOCIO_VIOLADA",
                        "Outra alteração estava sendo feita ao mesmo tempo e esta não foi gravada. "
                        + "Atualize a tela e tente novamente."));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidacao(MethodArgumentNotValidException ex) {
        List<String> detalhes = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .toList();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "DADOS_INVALIDOS", "Um ou mais campos são inválidos.", detalhes));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleCorpoInvalido(HttpMessageNotReadableException ex) {
        log.debug("Corpo de requisição inválido: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "CORPO_INVALIDO",
                        "Corpo da requisição inválido ou mal formatado (verifique datas e tipos de campo)."));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleParametroAusente(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "PARAMETRO_OBRIGATORIO_AUSENTE",
                        "Parâmetro obrigatório ausente: " + ex.getParameterName() + "."));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleParametroInvalido(MethodArgumentTypeMismatchException ex) {
        Class<?> tipo = ex.getRequiredType();
        // O default nao repete o nome da classe Java: "valor do tipo
        // StatusAgendamento" entregava um detalhe interno a quem chamou e nao
        // ajudava em nada quem ia corrigir a chamada. Para enum, o util e a
        // lista de valores aceitos.
        String descricao;
        if (tipo == null) {
            descricao = "formato valido";
        } else if (tipo.isEnum()) {
            descricao = "um destes valores: " + String.join(", ",
                    java.util.Arrays.stream(tipo.getEnumConstants()).map(String::valueOf).toList());
        } else {
            descricao = switch (tipo.getSimpleName()) {
                case "LocalDate" -> "data no formato AAAA-MM-DD";
                case "LocalTime" -> "hora no formato HH:MM";
                case "UUID" -> "identificador (UUID) valido";
                case "Integer", "Long", "Short" -> "numero inteiro";
                case "BigDecimal", "Double", "Float" -> "numero";
                case "Boolean" -> "true ou false";
                default -> "formato valido";
            };
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, "PARAMETRO_INVALIDO",
                        "Parâmetro '" + ex.getName() + "' inválido (esperado " + descricao + ")."));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleRotaInexistente(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(404, "ROTA_NAO_ENCONTRADA",
                        "Nenhum endpoint corresponde a esta rota: " + ex.getResourcePath()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMetodoNaoSuportado(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorResponse.of(405, "METODO_NAO_SUPORTADO",
                        "Método " + ex.getMethod() + " não é suportado nesta rota."));
    }

    /**
     * Duas gravacoes passaram pela checagem de versao ao mesmo tempo e o
     * UPDATE da segunda nao encontrou a linha na versao esperada. Mesma
     * resposta da checagem explicita: 409 e um pedido de recarregar.
     */
    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleConflitoDeVersao(
            org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
        log.warn("Conflito de versao ao gravar: {}", ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(409, "CONFLITO_DE_VERSAO",
                        "Este registro foi alterado por outra tela enquanto você editava. "
                        + "Recarregue e refaça a alteração — nada foi gravado por cima."));
    }

    /**
     * Banco fora do ar durante o processamento (fora do filtro de
     * autenticacao, que trata o proprio caso). 503, nunca 401: a credencial
     * da terapeuta nao tem nada a ver com a infraestrutura ter caido.
     */
    @ExceptionHandler({DependenciaIndisponivelException.class,
            org.springframework.dao.DataAccessResourceFailureException.class,
            org.springframework.transaction.CannotCreateTransactionException.class})
    public ResponseEntity<ErrorResponse> handleDependenciaIndisponivel(Exception ex) {
        log.error("Dependencia indisponivel: {}", ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponse.of(503, "SERVICO_INDISPONIVEL",
                        "O sistema está temporariamente indisponível. "
                        + "Sua sessão continua válida — tente novamente em instantes."));
    }

    /**
     * A IA e apoio, nao dependencia: quando ela falha o sistema responde 503
     * com uma mensagem acionavel e todo o resto continua funcionando.
     */
    @ExceptionHandler(com.terapia.api.ia.IaIndisponivelException.class)
    public ResponseEntity<ErrorResponse> handleIaIndisponivel(com.terapia.api.ia.IaIndisponivelException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponse.of(503, "IA_INDISPONIVEL", ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenerico(Exception ex) {
        log.error("Erro inesperado não mapeado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(500, "ERRO_INTERNO", "Ocorreu um erro inesperado. Tente novamente."));
    }
}
