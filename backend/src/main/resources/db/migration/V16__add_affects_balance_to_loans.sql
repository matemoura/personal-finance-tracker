-- Empréstimos criados antes desta migration já tiveram a saída (e os
-- recebimentos) lançadas à mão como transações, então ficam FALSE pra não
-- serem contados duas vezes no saldo. Só os novos (criados com TRUE pela
-- aplicação) descontam o valor emprestado e somam de volta cada recebimento.
ALTER TABLE loans ADD COLUMN affects_balance BOOLEAN NOT NULL DEFAULT FALSE;
