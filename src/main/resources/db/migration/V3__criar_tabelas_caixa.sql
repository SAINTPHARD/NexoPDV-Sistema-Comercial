-- Cria a tabela do turno de caixa independente do legado. 
CREATE TABLE public.caixa ( -- Armazena abertura e fechamento do turno.
    id BIGSERIAL PRIMARY KEY, -- Gera o identificador do caixa.
    data_abertura TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, -- Registra a abertura.
    data_fechamento TIMESTAMP, -- Registra o encerramento.
    valor_inicial NUMERIC(12, 2) NOT NULL CHECK (valor_inicial >= 0), -- Armazena o fundo inicial.
    valor_fechamento NUMERIC(12, 2), -- Armazena o saldo apurado.
    status VARCHAR(20) NOT NULL DEFAULT 'ABERTO' CHECK (status IN ('ABERTO', 'FECHADO')) -- Controla o estado do turno.
); -- Finaliza a tabela de caixa.

-- Impede duas aberturas simultâneas de caixa. 
CREATE UNIQUE INDEX ux_caixa_aberto_unico ON public.caixa (status) WHERE status = 'ABERTO'; -- Garante um turno aberto por vez.

-- Registra sangrias e suprimentos vinculados ao turno. 
CREATE TABLE public.movimentacoes_caixa ( -- Armazena movimentações financeiras do caixa.
    id BIGSERIAL PRIMARY KEY, -- Gera o identificador da movimentação.
    caixa_id BIGINT NOT NULL REFERENCES public.caixa(id) ON DELETE CASCADE, -- Liga a movimentação ao turno.
    tipo VARCHAR(20) NOT NULL CHECK (tipo IN ('SANGRIA', 'SUPRIMENTO')), -- Valida os tipos permitidos.
    valor NUMERIC(12, 2) NOT NULL CHECK (valor > 0), -- Exige valor positivo.
    observacao TEXT, -- Guarda o motivo informado.
    data_hora TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP -- Registra o horário da movimentação.
); -- Finaliza a tabela de movimentações.

-- Acelera a consulta do extrato em ordem cronológica. 
CREATE INDEX ix_movimentacoes_caixa_data ON public.movimentacoes_caixa (caixa_id, data_hora); -- Otimiza o histórico do turno.
