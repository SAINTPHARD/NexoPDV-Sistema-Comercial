ALTER TABLE public.vendas
    ADD COLUMN cancelamento_motivo VARCHAR(500),
    ADD COLUMN cancelada_em TIMESTAMP,
    ADD COLUMN cancelada_por_id BIGINT REFERENCES public.usuarios(id);
