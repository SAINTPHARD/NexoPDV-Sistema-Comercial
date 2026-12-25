package br.com.nexo.system.api.dto;

import jakarta.validation.constraints.NotNull;

public record ProdutoStatusRequest(
        @NotNull(message = "Informe se o produto deve ficar ativo.")
        Boolean ativo
) {}
