ALTER TABLE public.caixa ADD COLUMN chave_abertura UUID;

CREATE UNIQUE INDEX ux_caixa_chave_abertura
    ON public.caixa (chave_abertura) WHERE chave_abertura IS NOT NULL;
