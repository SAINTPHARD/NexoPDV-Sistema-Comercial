-- Move o caixa legado para a tabela canônica sem perder vínculos de vendas.
DO $$
DECLARE
    sequencia_caixa TEXT;
    ultimo_valor BIGINT;
    maior_id BIGINT;
BEGIN
    sequencia_caixa := pg_get_serial_sequence('public.caixa', 'id');
    EXECUTE format('SELECT last_value FROM %s', sequencia_caixa::REGCLASS)
        INTO ultimo_valor;
    SELECT COALESCE(MAX(id), 0) INTO maior_id FROM public.caixa;
    PERFORM setval(sequencia_caixa::REGCLASS, GREATEST(ultimo_valor, maior_id, 1), TRUE);
END $$;

CREATE TEMPORARY TABLE caixa_legado_mapa (
    id_legado BIGINT PRIMARY KEY,
    id_canonico BIGINT NOT NULL
) ON COMMIT DROP;

INSERT INTO caixa_legado_mapa (id_legado, id_canonico)
SELECT legado.id, nextval(pg_get_serial_sequence('public.caixa', 'id'))
FROM public.caixas AS legado;

DO $$
DECLARE
    constraint_fk RECORD;
    coluna_caixa SMALLINT;
BEGIN
    SELECT attnum INTO coluna_caixa
    FROM pg_attribute
    WHERE attrelid = 'public.vendas'::REGCLASS
      AND attname = 'caixa_id'
      AND NOT attisdropped;

    FOR constraint_fk IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'public.vendas'::REGCLASS
          AND contype = 'f'
          AND coluna_caixa = ANY(conkey)
    LOOP
        EXECUTE format('ALTER TABLE public.vendas DROP CONSTRAINT %I', constraint_fk.conname);
    END LOOP;
END $$;

WITH caixas_legados AS (
    SELECT legado.*,
           ROW_NUMBER() OVER (
               PARTITION BY UPPER(legado.status)
               ORDER BY legado.data_abertura DESC, legado.id DESC
           ) AS ordem_status
    FROM public.caixas AS legado
)
INSERT INTO public.caixa (id, data_abertura, data_fechamento, valor_inicial, valor_fechamento, status)
SELECT mapa.id_canonico,
       legado.data_abertura,
       legado.data_fechamento,
       legado.valor_inicial,
       legado.valor_final_informado,
       CASE
           WHEN UPPER(legado.status) = 'ABERTO'
                AND legado.ordem_status = 1
                AND NOT EXISTS (SELECT 1 FROM public.caixa WHERE status = 'ABERTO')
               THEN 'ABERTO'
           ELSE 'FECHADO'
       END
FROM caixas_legados AS legado
JOIN caixa_legado_mapa AS mapa ON mapa.id_legado = legado.id;

UPDATE public.vendas AS venda
SET caixa_id = mapa.id_canonico
FROM caixa_legado_mapa AS mapa
WHERE venda.caixa_id = mapa.id_legado;

DROP TABLE public.caixas;

ALTER TABLE public.vendas
    ADD CONSTRAINT fk_vendas_caixa
    FOREIGN KEY (caixa_id) REFERENCES public.caixa(id);

UPDATE public.usuarios
SET perfil = 'ADMIN'
WHERE LOWER(login) = 'admin';
