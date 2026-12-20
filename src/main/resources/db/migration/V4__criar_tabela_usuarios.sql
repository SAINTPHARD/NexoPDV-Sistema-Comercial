-- V1 já cria public.usuarios; esta migration ajusta o schema existente.
ALTER TABLE public.usuarios ALTER COLUMN nome TYPE VARCHAR(120);
ALTER TABLE public.usuarios ALTER COLUMN senha TYPE VARCHAR(255);

INSERT INTO public.usuarios (nome, login, senha, perfil, ativo)
VALUES
    ('Administrador Nexo', 'admin', 'admin', 'ADMIN', TRUE),
    ('Operador Caixa 01', 'caixa', '1234', 'OPERADOR', TRUE)
ON CONFLICT (login) DO NOTHING;
