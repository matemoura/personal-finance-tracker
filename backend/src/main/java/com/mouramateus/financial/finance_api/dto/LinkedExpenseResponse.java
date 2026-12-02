package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;

/** Despesa (conta a pagar ou transação) que um empréstimo ajudou a pagar. */
public record LinkedExpenseResponse(
        String kind,          // "BILL" ou "TRANSACTION"
        Long id,
        String description,
        BigDecimal amount
) {}
