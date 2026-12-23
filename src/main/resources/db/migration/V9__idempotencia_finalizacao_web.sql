-- Vendas desktop e legadas mantêm os campos NULL. Uma chave web identifica uma única venda.
ALTER TABLE public.vendas
    ADD COLUMN chave_finalizacao UUID,
    ADD COLUMN versao_carrinho BIGINT,
    ADD CONSTRAINT ck_venda_finalizacao_web CHECK (
        (chave_finalizacao IS NULL AND versao_carrinho IS NULL)
        OR (chave_finalizacao IS NOT NULL AND versao_carrinho IS NOT NULL AND versao_carrinho >= 1)
    );

CREATE UNIQUE INDEX ux_venda_chave_finalizacao
    ON public.vendas (chave_finalizacao) WHERE chave_finalizacao IS NOT NULL;
