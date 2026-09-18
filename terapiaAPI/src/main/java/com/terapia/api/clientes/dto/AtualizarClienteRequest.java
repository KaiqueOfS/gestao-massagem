package com.terapia.api.clientes.dto;

import com.terapia.api.clientes.Sexo;
import com.terapia.api.clientes.TipoAtendimento;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record AtualizarClienteRequest(
        @NotBlank(message = "Nome e obrigatorio.")
        @Size(max = 150, message = "Nome deve ter no maximo 150 caracteres.") String nome,
        LocalDate dataNascimento,
        @Size(max = 20, message = "Telefone deve ter no maximo 20 caracteres.") String telefone,
        @Email(message = "Email invalido.")
        @Size(max = 150, message = "Email deve ter no maximo 150 caracteres.") String email,
        Sexo sexo,
        @Size(max = 100, message = "Profissao deve ter no maximo 100 caracteres.") String profissao,
        String queixaPrincipal,
        String condicoesSaude,
        String medicamentos,
        String observacoes,
        @NotNull(message = "Tipo de atendimento e obrigatorio.") TipoAtendimento tipoAtendimento
) {}
