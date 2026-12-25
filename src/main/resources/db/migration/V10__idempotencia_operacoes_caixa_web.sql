-- Chaves opcionais: registros desktop e legados continuam intactos.
ALTER TABLE public.movimentacoes_caixa ADD COLUMN chave_operacao UUID;
CREATE UNIQUE INDEX ux_movimentacao_caixa_chave
    ON public.movimentacoes_caixa (caixa_id, chave_operacao) WHERE chave_operacao IS NOT NULL;

ALTER TABLE public.caixa ADD COLUMN chave_fechamento UUID,
    ADD COLUMN versao_fechamento VARCHAR(64),
    ADD CONSTRAINT ck_caixa_fechamento_web CHECK (
        (chave_fechamento IS NULL AND versao_fechamento IS NULL)
        OR (chave_fechamento IS NOT NULL AND versao_fechamento IS NOT NULL
            AND status = 'FECHADO' AND operador_fechamento_id IS NOT NULL AND valor_contado IS NOT NULL)
    );
