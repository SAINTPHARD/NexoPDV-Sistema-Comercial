-- O fluxo atual não possui abertura/seleção de caixa; deixa caixa_id opcional até esse fluxo existir.
ALTER TABLE vendas ALTER COLUMN caixa_id DROP NOT NULL;

-- Dados do pagamento e identificação opcional do consumidor usados no fechamento do PDV.
ALTER TABLE vendas
    ADD COLUMN valor_pago NUMERIC(10, 2) NOT NULL DEFAULT 0,
    ADD COLUMN troco NUMERIC(10, 2) NOT NULL DEFAULT 0,
    ADD COLUMN cpf_cliente VARCHAR(20);
