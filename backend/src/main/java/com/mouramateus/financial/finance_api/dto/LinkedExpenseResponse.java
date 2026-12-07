package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;

/**
 * Despesa que um empréstimo ajudou a pagar: conta a pagar, transação ou fatura de cartão.
 * Em INVOICE, id é o do cartão, year/month identificam a fatura e amount é nulo.
 */
public record LinkedExpenseResponse(
        String kind,          // "BILL", "TRANSACTION" ou "INVOICE"
        Long id,
        String description,
        BigDecimal amount,
        Integer year,         // só INVOICE
        Integer month         // só INVOICE
) {
    public LinkedExpenseResponse(String kind, Long id, String description, BigDecimal amount) {
        this(kind, id, description, amount, null, null);
    }
}
