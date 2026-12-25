package br.com.nexo.system.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ProdutoRequest(
        @Size(max = 50, message = "O código de barras deve ter até 50 caracteres.")
        String codigoBarras,

        @NotBlank(message = "A descrição do produto é obrigatória.")
        @Size(max = 150, message = "A descrição deve ter até 150 caracteres.")
        String descricao,

        @NotNull(message = "O preço de venda é obrigatório.")
        @DecimalMin(value = "0.01", message = "O preço de venda deve ser maior que zero.")
        BigDecimal precoVenda,

        @DecimalMin(value = "0.000", message = "O estoque atual não pode ser negativo.")
        BigDecimal estoqueAtual
) {}
