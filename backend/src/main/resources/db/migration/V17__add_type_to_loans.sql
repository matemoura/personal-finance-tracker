-- LENT = emprestei dinheiro e vou receber de volta (comportamento original).
-- BORROWED = peguei dinheiro emprestado e preciso pagar a pessoa.
-- Os empréstimos existentes são todos de dinheiro emprestado a outras pessoas.
ALTER TABLE loans ADD COLUMN loan_type VARCHAR(10) NOT NULL DEFAULT 'LENT';
