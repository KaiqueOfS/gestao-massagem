-- Banco separado para os testes de integracao.
--
-- As suites limpam tabelas entre casos; apontar isso para o banco de
-- desenvolvimento apagaria dados de trabalho. Com um banco proprio, rodar a
-- suite e sempre seguro.
--
-- Este script roda apenas na primeira criacao do volume do Postgres.
CREATE DATABASE terapia_test OWNER terapia;
