package br.com.nexo.system.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Intenção de pagamento do rascunho; preços e itens jamais vêm do corpo HTTP. */
public record FinalizacaoVenda(UUID chave, Long caixaId, Long versao, String formaPagamento,
                              BigDecimal valorPago, Boolean recebimentoConfirmado) {}
