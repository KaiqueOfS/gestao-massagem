-- Marca do momento em que os access tokens anteriores deixaram de valer.
--
-- O access token e um JWT stateless: sem isto, sair do sistema revoga apenas
-- o refresh token, e o access token continua abrindo prontuario por ate 15
-- minutos. Em um sistema com dado clinico, "sair" precisa encerrar de fato.
--
-- O logout grava o instante atual aqui; o filtro de autenticacao recusa
-- qualquer token emitido antes dessa marca.
ALTER TABLE usuarios
    ADD COLUMN tokens_validos_apos TIMESTAMP;
