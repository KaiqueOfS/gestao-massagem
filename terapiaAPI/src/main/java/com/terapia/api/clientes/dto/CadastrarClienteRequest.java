package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.Sexo;
import com.terapia.api.clientes.TipoAtendimento;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

public record CadastrarClienteRequest(
        @NotBlank(message = "Nome é obrigatório.")
        @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres.") String nome,
        @Past(message = "Data de nascimento deve ser uma data passada.")
        LocalDate dataNascimento,
        @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres.")
        @Pattern(regexp = Telefone.REGEX, message = Telefone.MENSAGEM) String telefone,
        @Email(message = "E-mail inválido.")
        @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres.") String email,
        Sexo sexo,
        @Size(max = 100, message = "Profissão deve ter no máximo 100 caracteres.") String profissao,
        @Size(max = 2000, message = "Queixa principal: texto longo demais (máximo 2000 caracteres).") String queixaPrincipal,
        @Size(max = 2000, message = "Condições de saúde: texto longo demais (máximo 2000 caracteres).") String condicoesSaude,
        @Size(max = 2000, message = "Medicamentos: texto longo demais (máximo 2000 caracteres).") String medicamentos,
        @Size(max = 4000, message = "Observações: texto longo demais (máximo 4000 caracteres).") String observacoes,
        TipoAtendimento tipoAtendimento
) {}
