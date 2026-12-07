-- Empréstimo que peguei também pode ser vinculado a uma fatura de cartão
-- (cartão + mês da fatura) que ele ajudou a pagar. Continua só informativo e
-- não combina com o vínculo a conta ou transação. Se o cartão for apagado, o
-- empréstimo permanece e só perde o vínculo.
ALTER TABLE loans ADD COLUMN card_id BIGINT;
ALTER TABLE loans ADD COLUMN invoice_year INTEGER;
ALTER TABLE loans ADD COLUMN invoice_month INTEGER;

ALTER TABLE loans ADD CONSTRAINT fk_loan_card
    FOREIGN KEY (card_id) REFERENCES cards(id) ON DELETE SET NULL;
