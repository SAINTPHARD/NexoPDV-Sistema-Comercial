-- Tabela de Operadores e Gerentes
CREATE TABLE usuarios (
    id BIGSERIAL PRIMARY KEY,
    nome VARCHAR(100) NOT NULL,
    login VARCHAR(50) NOT NULL UNIQUE,
    senha VARCHAR(255) NOT NULL,
    perfil VARCHAR(20) NOT NULL, -- 'OPERADOR' ou 'GERENTE'
    ativo BOOLEAN NOT NULL DEFAULT TRUE
);

-- Tabela de Produtos (Supermercado, Farmácia, Padaria)
CREATE TABLE produtos (
    id BIGSERIAL PRIMARY KEY,
    codigo_barras VARCHAR(50) UNIQUE,
    descricao VARCHAR(150) NOT NULL,
    preco_venda NUMERIC(10, 2) NOT NULL,
    preco_custo NUMERIC(10, 2),
    estoque_atual NUMERIC(10, 3) NOT NULL DEFAULT 0,
    pesavel BOOLEAN NOT NULL DEFAULT FALSE, -- TRUE para itens de balança (pão, frios, hortifruti)
    ncm VARCHAR(10),
    ativo BOOLEAN NOT NULL DEFAULT TRUE
);

-- Controle de Abertura e Fechamento de Caixa
CREATE TABLE caixas (
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id),
    data_abertura TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    data_fechamento TIMESTAMP,
    valor_inicial NUMERIC(10, 2) NOT NULL,
    valor_final_informado NUMERIC(10, 2),
    status VARCHAR(20) NOT NULL -- 'ABERTO' ou 'FECHADO'
);

-- Cabeçalho das Vendas
CREATE TABLE vendas (
    id BIGSERIAL PRIMARY KEY,
    caixa_id BIGINT NOT NULL REFERENCES caixas(id),
    data_hora TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    valor_total NUMERIC(10, 2) NOT NULL,
    forma_pagamento VARCHAR(30) NOT NULL, -- 'DINHEIRO', 'CREDITO', 'DEBITO', 'PIX'
    status VARCHAR(20) NOT NULL, -- 'CONCLUIDA', 'CANCELADA'
    sincronizado_nuvem BOOLEAN NOT NULL DEFAULT FALSE
);

-- Itens de cada Venda
CREATE TABLE itens_venda (
    id BIGSERIAL PRIMARY KEY,
    venda_id BIGINT NOT NULL REFERENCES vendas(id),
    produto_id BIGINT NOT NULL REFERENCES produtos(id),
    quantidade NUMERIC(10, 3) NOT NULL,
    preco_unitario NUMERIC(10, 2) NOT NULL,
    subtotal NUMERIC(10, 2) NOT NULL,
    cancelado BOOLEAN NOT NULL DEFAULT FALSE
);

-- Inserir um usuário admin e 2 produtos de teste para validar o PDV
INSERT INTO usuarios (nome, login, senha, perfil) 
VALUES ('Administrador Nexo', 'admin', '1234', 'GERENTE');

INSERT INTO produtos (codigo_barras, descricao, preco_venda, estoque_atual, pesavel) 
VALUES 
('7891000100103', 'LEITE INTEGRAL 1L', 5.49, 100.000, FALSE),
('00001', 'PAO FRANCES KG', 14.90, 50.000, TRUE);