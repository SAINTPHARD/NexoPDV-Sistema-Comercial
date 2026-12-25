package br.com.nexo.system.dto;

import br.com.nexo.system.domain.MovimentacaoCaixa;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Extrato e confirmação sem exposição de entidades JPA. */
public record MovimentoCaixaDto(Long id, Long caixaId, UUID chave, String tipo, BigDecimal valor,
        String observacao, LocalDateTime dataHora, Long operadorId) {
    public static MovimentoCaixaDto de(MovimentacaoCaixa m) {
        return new MovimentoCaixaDto(m.getId(), m.getCaixa().getId(), m.getChaveOperacao(),
                m.getTipo(), m.getValor(), m.getObservacao(), m.getDataHora(), m.getOperadorId());
    }
}
