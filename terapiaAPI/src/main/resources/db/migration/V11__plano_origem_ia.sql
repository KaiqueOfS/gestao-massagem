-- Regra do produto: "a IA sugere, a terapeuta decide". Para que isso seja
-- verificavel depois, o plano registra se o texto salvo nasceu de uma
-- sugestao da IA revisada pela terapeuta ou se foi escrito do zero.
-- Nao muda quem decide: em ambos os casos quem salvou foi a terapeuta.
ALTER TABLE planos_terapeuticos
    ADD COLUMN origem VARCHAR(20) NOT NULL DEFAULT 'MANUAL';

ALTER TABLE planos_terapeuticos
    ADD CONSTRAINT ck_planos_origem CHECK (origem IN ('MANUAL', 'SUGESTAO_IA_REVISADA'));
