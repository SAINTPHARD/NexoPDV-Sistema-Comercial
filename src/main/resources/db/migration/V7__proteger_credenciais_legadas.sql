-- Não reescreve as migrations anteriores nem mantém senhas em texto simples.
ALTER TABLE public.usuarios
    ADD COLUMN redefinicao_pendente BOOLEAN NOT NULL DEFAULT FALSE;

-- Contas legadas precisam de redefinição segura; nunca reativar com senha padrão.
UPDATE public.usuarios
SET senha = '{RESET_REQUIRED}', ativo = FALSE, redefinicao_pendente = TRUE
WHERE senha !~ '^[$]2[aby][$][0-9]{2}[$][./A-Za-z0-9]{53}$';
