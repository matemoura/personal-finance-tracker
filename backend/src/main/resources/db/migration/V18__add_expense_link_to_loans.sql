-- Empréstimo que peguei pode ser vinculado à despesa que ele ajudou a pagar:
-- uma conta a pagar OU uma transação de despesa (nunca as duas). É só
-- informativo, não muda o saldo. Se a conta/transação for apagada, o
-- empréstimo continua existindo, só perde o vínculo.
ALTER TABLE loans ADD COLUMN bill_id BIGINT;
ALTER TABLE loans ADD COLUMN transaction_id BIGINT;

ALTER TABLE loans ADD CONSTRAINT fk_loan_bill
    FOREIGN KEY (bill_id) REFERENCES bills(id) ON DELETE SET NULL;
ALTER TABLE loans ADD CONSTRAINT fk_loan_transaction
    FOREIGN KEY (transaction_id) REFERENCES transactions(id) ON DELETE SET NULL;
