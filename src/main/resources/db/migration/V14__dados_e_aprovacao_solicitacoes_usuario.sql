ALTER TABLE public.usuarios
    ADD COLUMN cargo_funcao VARCHAR(120),
    ADD COLUMN contato VARCHAR(160),
    ADD COLUMN observacao_solicitacao VARCHAR(500),
    ADD COLUMN solicitacao_pendente BOOLEAN NOT NULL DEFAULT FALSE;
