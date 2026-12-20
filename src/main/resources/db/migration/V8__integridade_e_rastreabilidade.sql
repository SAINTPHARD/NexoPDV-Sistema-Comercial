-- Preserva vendas e turnos antigos. Campos de auditoria desconhecidos permanecem NULL.
ALTER TABLE public.produtos ADD COLUMN versao BIGINT NOT NULL DEFAULT 0;

ALTER TABLE public.vendas
    ADD COLUMN operador_id BIGINT REFERENCES public.usuarios(id),
    ADD COLUMN operador_nome VARCHAR(120);
ALTER TABLE public.itens_venda
    ADD COLUMN codigo_barras_snapshot VARCHAR(50),
    ADD COLUMN descricao_snapshot VARCHAR(150);
ALTER TABLE public.caixa
    ADD COLUMN operador_abertura_id BIGINT REFERENCES public.usuarios(id),
    ADD COLUMN operador_fechamento_id BIGINT REFERENCES public.usuarios(id),
    ADD COLUMN valor_contado NUMERIC(12,2),
    ADD COLUMN diferenca_caixa NUMERIC(12,2);
ALTER TABLE public.movimentacoes_caixa
    ADD COLUMN operador_id BIGINT REFERENCES public.usuarios(id);

-- Regras para novos registros, sem alterar ou descartar históricos legados.
ALTER TABLE public.produtos ADD CONSTRAINT ck_produtos_preco_estoque
    CHECK (preco_venda > 0 AND estoque_atual >= 0) NOT VALID;
ALTER TABLE public.itens_venda ADD CONSTRAINT ck_itens_venda_quantidade_valores
    CHECK (quantidade > 0 AND preco_unitario > 0 AND subtotal >= 0) NOT VALID;
ALTER TABLE public.caixa ADD CONSTRAINT ck_caixa_contagem
    CHECK (valor_contado IS NULL OR (valor_contado >= 0 AND valor_fechamento IS NOT NULL AND diferenca_caixa IS NOT NULL AND diferenca_caixa = valor_contado - valor_fechamento)) NOT VALID;

CREATE INDEX ix_vendas_caixa_status_pagamento ON public.vendas (caixa_id, status, forma_pagamento);
CREATE INDEX ix_vendas_data_id ON public.vendas (data_hora DESC, id DESC);
